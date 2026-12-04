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
import com.project.online_platform.learning.exception.LearningErrors;
import com.project.online_platform.learning.repository.SyncOperationRepository;
import com.project.online_platform.learning.service.StudyService.PositionMode;
import com.project.online_platform.shared.error.ApiException;

/**
 * UC-OFF-06 Synchronise offline work (server side of FR-OFF-09 to FR-OFF-12).
 * <ul>
 * <li>operations are applied in the order of their device time (BR-OFF-04);</li>
 * <li>each operation id takes effect at most once: a resend answers DUPLICATE (FR-OFF-12);</li>
 * <li>positions: the furthest wins; completion is never reverted (BR-OFF-02);</li>
 * <li>each operation runs in its own transaction, so one rejected operation does not fail the others;</li>
 * <li>an operation with an invalid field is REJECTED with VALIDATION_ERROR and not stored, so it is checked again
 * when it is sent again.</li>
 * </ul>
 * Not {@code @Transactional}: {@link StudyService} opens one transaction per operation. If the server stops between
 * applying and recording an operation, the resend applies it again, which is harmless because both operation types
 * are idempotent (NFR-REL-05).
 */
@Service
public class OfflineSyncService {

    public static final int MAX_OPERATIONS = 100;

    private final StudyService study;
    private final SyncOperationRepository syncOperations;
    private final Clock clock;

    public OfflineSyncService(StudyService study, SyncOperationRepository syncOperations, Clock clock) {
        this.study = study;
        this.syncOperations = syncOperations;
        this.clock = clock;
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
        Map<UUID, Result> firstResult = new HashMap<>(); // operations already handled in this request
        Set<UUID> touchedCourses = new LinkedHashSet<>();

        for (int i : order) {
            SyncOperation op = operations.get(i);
            Result earlier = firstResult.get(op.operationId());
            if (earlier != null) {
                resultByIndex.put(i, duplicate(op.operationId(), earlier.status(), earlier.code()));
                continue;
            }
            Optional<SyncOperationEntity> stored = syncOperations.findById(op.operationId());
            if (stored.isPresent()) {
                resultByIndex.put(i, duplicate(op.operationId(), Status.valueOf(stored.get().getResult()),
                        stored.get().getCode()));
                continue;
            }
            SyncOperationType type = typeOf(op);
            Result result;
            if (!isValid(op, type)) {
                result = new Result(op.operationId(), Status.REJECTED, "VALIDATION_ERROR"); // not stored
            } else {
                result = apply(userId, op, type);
                if (result.status() != Status.REJECTED) {
                    touchedCourses.add(op.courseId());
                }
                if (!"CONCURRENT_UPDATE".equals(result.code())) { // the device may retry those
                    result = record(userId, op, type, result);
                }
            }
            firstResult.put(op.operationId(), result);
            resultByIndex.put(i, result);
        }
        List<Result> results = IntStream.range(0, operations.size()).mapToObj(resultByIndex::get).toList();
        List<ProgressResponse> progress = touchedCourses.stream().map(c -> progressOrNull(userId, c))
                .filter(Objects::nonNull).toList();
        return new SyncResponse(results, progress);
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
            return new Result(op.operationId(), Status.REJECTED, "CONCURRENT_UPDATE");
        }
    }

    private Result record(UUID userId, SyncOperation op, SyncOperationType type, Result result) {
        try {
            syncOperations.save(new SyncOperationEntity(op.operationId(), userId, type.name(),
                    result.status().name(), result.code(), clock.instant()));
            return result;
        } catch (DataIntegrityViolationException sentTwiceAtTheSameTime) {
            return new Result(op.operationId(), Status.DUPLICATE, null, null);
        }
    }

    private static Result duplicate(UUID operationId, Status previous, String code) {
        return new Result(operationId, Status.DUPLICATE, previous, code);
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
