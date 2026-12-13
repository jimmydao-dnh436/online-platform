package com.project.online_platform.learning.service;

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
 * <li>CONCURRENT_UPDATE is not stored either: the device may retry it;</li>
 * <li>COURSE_NOT_AVAILABLE (the course is hidden or back to DRAFT) is REJECTED and not stored either: the block is
 * temporary, and a receipt would turn the resend after the course is restored into a DUPLICATE of the rejection, so
 * the learner's offline work would never be applied.</li>
 * </ul>
 * Not {@code @Transactional}: {@link SyncOperationExecutor} opens one transaction per operation in which the progress
 * change and its receipt are written together, so the server stopping (or the receipt failing) between the two leaves
 * neither: the resend applies the operation exactly once (NFR-REL-05). This class decides what to answer and what
 * to store after the executor's transaction has ended, which is why it must stay outside any transaction.
 */
@Service
public class OfflineSyncService {

    public static final int MAX_OPERATIONS = 100;

    static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    static final String CONCURRENT_UPDATE = "CONCURRENT_UPDATE";
    static final String OPERATION_ID_REUSED = "OPERATION_ID_REUSED";
    static final String COURSE_NOT_AVAILABLE = "COURSE_NOT_AVAILABLE";

    private final StudyService study;
    private final SyncOperationRepository syncOperations;
    private final SyncOperationExecutor executor;

    public OfflineSyncService(StudyService study, SyncOperationRepository syncOperations,
            SyncOperationExecutor executor) {
        this.study = study;
        this.syncOperations = syncOperations;
        this.executor = executor;
    }

    /** What this request already decided for an operation id: enough to answer a repeat of the id. */
    private record Seen(String digest, Status status, String code, boolean recorded) {

        /** {@code recorded} is false for the retryable codes CONCURRENT_UPDATE and COURSE_NOT_AVAILABLE: no receipt. */
        static Seen of(String digest, Result result) {
            Status original = result.status() == Status.DUPLICATE ? result.previousStatus() : result.status();
            boolean retryable = CONCURRENT_UPDATE.equals(result.code()) || COURSE_NOT_AVAILABLE.equals(result.code());
            return new Seen(digest, original, result.code(), !retryable);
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
        try {
            Result result = executor.applyAndRecord(userId, op, type, digest);
            touchedCourses.add(op.courseId()); // APPLIED or IGNORED: the course's progress is part of the answer
            return result;
        } catch (ApiException ex) {
            if (COURSE_NOT_AVAILABLE.equals(ex.getCode())) {
                // Temporary block: answer it but keep no receipt, so the same operation is tried again later.
                return new Result(op.operationId(), Status.REJECTED, COURSE_NOT_AVAILABLE);
            }
            // The executor's transaction rolled back, so nothing of this operation was written. The rejection itself
            // is stored afterwards, in its own transaction, so that a resend answers the same code.
            return reject(userId, op, type, digest, ex.getCode());
        } catch (OptimisticLockingFailureException ex) {
            // Nothing was written and no receipt is stored: the device may retry.
            return new Result(op.operationId(), Status.REJECTED, CONCURRENT_UPDATE);
        } catch (DataIntegrityViolationException ex) {
            // Either the receipt's primary key (a concurrent request with the same account and id committed first)
            // or a progress constraint (two first writes of the same lesson). Both rolled back whatever this request
            // did; the stored receipt, if any, is the winner's and decides the answer.
            touchedCourses.add(op.courseId());
            return answerFromStoredReceipt(userId, op, digest);
        }
    }

    /** Stores the rejection of a business rule and answers it; if a concurrent request stored a receipt first, that one decides. */
    private Result reject(UUID userId, SyncOperation op, SyncOperationType type, String digest, String code) {
        try {
            executor.recordRejection(userId, op, type, digest, code);
            return new Result(op.operationId(), Status.REJECTED, code);
        } catch (DataIntegrityViolationException lostTheRace) {
            return answerFromStoredReceipt(userId, op, digest);
        }
    }

    /**
     * Reads back the receipt that a failed insert collided with and answers exactly as for any stored receipt, so a
     * different payload is never acknowledged as a replay.
     */
    private Result answerFromStoredReceipt(UUID userId, SyncOperation op, String digest) {
        return syncOperations.findById(new SyncOperationKey(userId, op.operationId()))
                .map(winner -> answerFromReceipt(op.operationId(), digest, winner))
                // No receipt although the write failed (should not happen): let the device retry.
                .orElseGet(() -> new Result(op.operationId(), Status.REJECTED, CONCURRENT_UPDATE));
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
