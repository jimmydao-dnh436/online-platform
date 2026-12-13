package com.project.online_platform.learning.service;

import org.springframework.context.ApplicationContext;

import com.project.online_platform.learning.repository.SyncOperationRepository;

/**
 * Lets tests outside this package build an {@link OfflineSyncService} whose own receipt lookups go through a custom
 * repository (for example one that misses once) while the transactional {@link SyncOperationExecutor} is still the
 * real, proxied bean of the running application. The executor is package-private on purpose, so this is the only
 * place that has to name it.
 */
public final class SyncTestWiring {

    private SyncTestWiring() {
    }

    /** {@code lookups} is used by the service itself; the executor keeps writing through the real repository. */
    public static OfflineSyncService serviceWithLookups(ApplicationContext context, StudyService study,
            SyncOperationRepository lookups) {
        return new OfflineSyncService(study, lookups, context.getBean(SyncOperationExecutor.class));
    }
}
