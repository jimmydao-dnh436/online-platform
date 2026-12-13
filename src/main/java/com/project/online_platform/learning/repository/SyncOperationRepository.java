package com.project.online_platform.learning.repository;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.learning.entity.SyncOperationEntity;
import com.project.online_platform.learning.entity.SyncOperationKey;

/** Receipts of processed offline operations, looked up by (account, operation id). */
public interface SyncOperationRepository extends JpaRepository<SyncOperationEntity, SyncOperationKey> {

    /**
     * Deletes up to {@code batch} receipts processed before {@code cutoff}. The LIMIT lives in a sub-select because
     * PostgreSQL's DELETE has none; the oldest rows are not guaranteed to go first, which does not matter because the
     * caller repeats until a batch comes back short.
     *
     * @return how many rows were deleted
     */
    @Modifying
    @Query(value = "DELETE FROM sync_operations WHERE (user_id, operation_id) IN "
            + "(SELECT user_id, operation_id FROM sync_operations WHERE processed_at < :cutoff LIMIT :batch)",
            nativeQuery = true)
    int deleteProcessedBefore(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}
