package com.project.online_platform.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import com.project.online_platform.admin.dto.AuditFilter;
import com.project.online_platform.admin.entity.AuditEntryEntity;
import com.project.online_platform.admin.repository.AuditEntryRepository;
import com.project.online_platform.shared.AuditEvent;
import com.project.online_platform.shared.error.ApiException;

class AuditLogServiceTest {

    private final AuditEntryRepository repository = mock(AuditEntryRepository.class);
    private final AuditLogService service = new AuditLogService(repository, Clock.systemUTC());

    @Test
    void theFilterAcceptsTheSameActionsTheAuditEventContractAndTheTableAllow() {
        // One source of truth per layer: the SQL CHECK (V19), AuditEvent.ACTIONS and this filter list move together.
        assertThat(Set.copyOf(AuditLogService.ACTIONS)).isEqualTo(AuditEvent.ACTIONS);
        assertThat(AuditLogService.ACTIONS).contains("CATEGORY_CREATED", "CATEGORY_VISIBILITY_CHANGED");
    }

    @Test
    void searchCanFilterByTheCategoryActionsInAnyCase() {
        when(repository.findAll(any(Specification.class), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new PageImpl<AuditEntryEntity>(java.util.List.of()));

        assertThat(service.search(new AuditFilter("category_created", null), PageRequest.of(0, 10))).isEmpty();
        assertThat(service.search(new AuditFilter("CATEGORY_VISIBILITY_CHANGED", null), PageRequest.of(0, 10)))
                .isEmpty();
    }

    @Test
    void searchStillRejectsAnUnknownAction() {
        assertThatThrownBy(() -> service.search(new AuditFilter("CATEGORY_DELETED", null), PageRequest.of(0, 10)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo("VALIDATION_ERROR"));
    }
}
