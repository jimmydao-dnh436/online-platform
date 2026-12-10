package com.project.online_platform.learning.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import com.project.online_platform.learning.dto.request.SavePositionRequest;
import com.project.online_platform.learning.dto.request.SyncOperation;
import com.project.online_platform.learning.dto.request.SyncOperationType;
import com.project.online_platform.learning.dto.response.ProgressResponse;
import com.project.online_platform.learning.dto.response.SyncResponse;
import com.project.online_platform.learning.dto.response.SyncResponse.Result;
import com.project.online_platform.learning.dto.response.SyncResponse.Status;
import com.project.online_platform.learning.entity.SyncOperationEntity;
import com.project.online_platform.learning.entity.SyncOperationKey;
import com.project.online_platform.learning.exception.LearningErrors;
import com.project.online_platform.learning.repository.SyncOperationRepository;
import com.project.online_platform.learning.service.StudyService.PositionMode;
import com.project.online_platform.shared.error.ApiException;

/**
 * UC-OFF-06 Synchronise offline work (server side of FR-OFF-09 to FR-OFF-12).
 * <ul>
 * <li>operations are applied in the order of their device time (BR-OFF-04);</li>
 * <li>a receipt is identified by (account, operation id) and stores a digest of the payload
 * ({@link SyncPayloadDigest}). An exact resend answers DUPLICATE with the stored outcome and takes effect once
 * (FR-OFF-12); the same id with a different payload is REJECTED with OPERATION_ID_REUSED and never overwrites
 * the receipt; another account using the same id is an independent request;</li>
 * <li>a legacy receipt has no digest, so its payload cannot be verified: any resend of its id answers DUPLICATE with
 * the stored outcome and is not applied again (the conservative choice: an old operation is never re-applied
 * silently, at the price that a conflicting reuse of a legacy id is not detected);</li>
 * <li>positions: the furthest wins; completion is never reverted (BR-OFF-02);</li>
 * <li>each operation runs in its own transaction, so one rejected operation does not fail the others;</li>
 * <li>an operation with an invalid field is REJECTED with VALIDATION_ERROR and not stored, so it is checked again
 * when it is sent again (it can never be an exact replay);</li>
 * <li>CONCURRENT_UPDATE is not stored either: the device may retry it.</li>
 * </ul>
 * Not {@code @Transactional}: {@link StudyService} opens one transaction per operation. If the server stops between
 * applying and recording an operation, the resend applies it again, which is harmless because both operation types
 * are idempotent (NFR-REL-05).
 */
@Service
public class OfflineSyncService {

    public static final int MAX_OPERATIONS = 100;

    static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    static final String CONCURRENT_UPDATE = "CONCURRENT_UPDATE";
    static final String OPERATION_ID_REUSED = "OPERATION_ID_REUSED";

    private final StudyService study;
    private final SyncOperationRepository syncOperations;
    private final Clock clock;

    public OfflineSyncService(StudyService study, SyncOperationRepository syncOperations, Clock clock) {
        this.study = study;
        this.syncOperations = syncOperations;
        this.clock = clock;
    }

    /** What this request already decided for an operation id: enough to answer a repeat of the id. */
    private record Seen(String digest, Status status, String code, boolean recorded) {

        /** {@code recorded} is false for the retryable CONCURRENT_UPDATE, which has no receipt. */
        static Seen of(String digest, Result result) {
            Status original = result.status() == Status.DUPLICATE ? result.previousStatus() : result.status();
            return new Seen(digest, original, result.code(), !CONCURRENT_UPDATE.equals(result.code()));
        }
    }

    public SyncResponse sync(UUID userId, List<SyncOperation> operations) {
        if (operations.size() > MAX_OPERATIONS) {
            throw LearningErrors.syncBatchTooLarge(MAX_OPERATIONS);
        }
        List<Integer> order = IntStream.range(0, operations.size()).boxed()
                .sorted(Comparator.comparing((Integer i) -> operations.get(i).recordedAt(),
                        Comparator.nullsLast(Comparator.<Instant>naturalOrder())).thenComparing(i -> i))
                .toList();
        Map<Integer, Result> resultByIndex = new HashMap<>();
        Map<UUID, Seen> handledInRequest = new HashMap<>();
        Set<UUID> touchedCourses = new LinkedHashSet<>();

        for (int i : order) {
            SyncOperation op = operations.get(i);
            SyncOperationType type = typeOf(op);
            if (!isValid(op, type)) {
                resultByIndex.put(i, new Result(op.operationId(), Status.REJECTED, VALIDATION_ERROR)); // not stored
                continue;
            }
            String digest = SyncPayloadDigest.digest(op, type);
            Result result = answerFromEarlierInRequest(op.operationId(), digest, handledInRequest.get(op.operationId()))
                    .orElseGet(() -> process(userId, op, type, digest, touchedCourses));
            if (!OPERATION_ID_REUSED.equals(result.code())) {
                handledInRequest.put(op.operationId(), Seen.of(digest, result));
            }
            resultByIndex.put(i, result);
        }
        List<Result> results = IntStream.range(0, operations.size()).mapToObj(resultByIndex::get).toList();
        List<ProgressResponse> progress = touchedCourses.stream().map(c -> progressOrNull(userId, c))
                .filter(Objects::nonNull).toList();
        return new SyncResponse(results, progress);
    }

    /**
     * A repeat of an id inside one request. Empty when the id was not seen yet, or when its first occurrence was the
     * retryable CONCURRENT_UPDATE (nothing was recorded, so the repeat takes the normal path and is tried again).
     */
    private static Optional<Result> answerFromEarlierInRequest(UUID operationId, String digest, Seen earlier) {
        if (earlier == null) {
            return Optional.empty();
        }
        if (!earlier.digest().equals(digest)) {
            return Optional.of(reused(operationId));
        }
        return earlier.recorded() ? Optional.of(duplicate(operationId, earlier.status(), earlier.code()))
                : Optional.empty();
    }

    /** One valid operation that this request has not answered yet: look for this account's receipt, else apply. */
    private Result process(UUID userId, SyncOperation op, SyncOperationType type, String digest,
            Set<UUID> touchedCourses) {
        // The key includes the account, so another account's receipt for the same id is never found here.
        Optional<SyncOperationEntity> receipt = syncOperations.findById(new SyncOperationKey(userId, op.operationId()));
        if (receipt.isPresent()) {
            return answerFromReceipt(op.operationId(), digest, receipt.get());
        }
        Result result = apply(userId, op, type);
        if (result.status() != Status.REJECTED) {
            touchedCourses.add(op.courseId());
        }
        if (CONCURRENT_UPDATE.equals(result.code())) { // the device may retry those
            return result;
        }
        return record(userId, op, type, digest, result);
    }

    private Result apply(UUID userId, SyncOperation op, SyncOperationType type) {
        try {
            return switch (type) {
                case SAVE_POSITION -> {
                    var res = study.savePosition(userId, op.courseId(), op.lessonId(),
                            new SavePositionRequest(op.positionSeconds(), op.positionPercent(), op.recordedAt()),
                            PositionMode.FURTHEST);
                    yield new Result(op.operationId(), res.applied() ? Status.APPLIED : Status.IGNORED, null);
                }
                case COMPLETE_LESSON -> {
                    study.complete(userId, op.courseId(), op.lessonId(), op.recordedAt());
                    yield new Result(op.operationId(), Status.APPLIED, null);
                }
            };
        } catch (ApiException ex) {
            return new Result(op.operationId(), Status.REJECTED, ex.getCode());
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException ex) {
            return new Result(op.operationId(), Status.REJECTED, CONCURRENT_UPDATE);
        }
    }

    /**
     * Stores the receipt. If a concurrent request with the same (account, id) committed first, the primary key rejects
     * this insert; the stored receipt is then read back and decides the answer exactly as for any stored receipt, so a
     * different payload is never acknowledged as a replay.
     */
    private Result record(UUID userId, SyncOperation op, SyncOperationType type, String digest, Result result) {
        try {
            syncOperations.save(new SyncOperationEntity(userId, op.operationId(), type.name(), result.status().name(),
                    result.code(), digest, clock.instant()));
            return result;
        } catch (DataIntegrityViolationException lostTheRace) {
            return syncOperations.findById(new SyncOperationKey(userId, op.operationId()))
                    .map(winner -> answerFromReceipt(op.operationId(), digest, winner))
                    // No receipt although the insert failed (should not happen): let the device retry.
                    .orElseGet(() -> new Result(op.operationId(), Status.REJECTED, CONCURRENT_UPDATE));
        }
    }

    /**
     * Answer for an id that already has a receipt. A legacy receipt has no digest to compare, so it counts as a
     * replay; otherwise the digests must be equal.
     */
    private static Result answerFromReceipt(UUID operationId, String digest, SyncOperationEntity receipt) {
        String storedDigest = receipt.getPayloadDigest();
        if (storedDigest != null && !storedDigest.equals(digest)) {
            return reused(operationId);
        }
        return duplicate(operationId, Status.valueOf(receipt.getResult()), receipt.getCode());
    }

    private static Result duplicate(UUID operationId, Status previous, String code) {
        return new Result(operationId, Status.DUPLICATE, previous, code);
    }

    private static Result reused(UUID operationId) {
        return new Result(operationId, Status.REJECTED, OPERATION_ID_REUSED);
    }

    /** {@code null} when the text is missing or not an operation type. */
    private static SyncOperationType typeOf(SyncOperation op) {
        try {
            return op.type() == null ? null : SyncOperationType.valueOf(op.type());
        } catch (IllegalArgumentException unknownType) {
            return null;
        }
    }

    private static boolean isValid(SyncOperation op, SyncOperationType type) {
        if (type == null || op.courseId() == null || op.lessonId() == null || op.recordedAt() == null) {
            return false;
        }
        Integer seconds = op.positionSeconds();
        Integer percent = op.positionPercent();
        if ((seconds != null && seconds < 0) || (percent != null && (percent < 0 || percent > 100))) {
            return false;
        }
        return type != SyncOperationType.SAVE_POSITION || seconds != null || percent != null;
    }

    private ProgressResponse progressOrNull(UUID userId, UUID courseId) {
        try {
            return study.progress(userId, courseId);
        } catch (ApiException ex) {
            return null;
        }
    }
}
