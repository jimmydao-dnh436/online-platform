package com.project.online_platform.admin.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import com.project.online_platform.admin.dto.AuditFilter;
import com.project.online_platform.admin.entity.AuditEntryEntity;
import com.project.online_platform.admin.repository.AuditEntryRepository;
import com.project.online_platform.shared.contract.ContentModeration;

/**
 * Filter values are upper-cased before they are compared with the fixed enum names. With the JVM default locale set to
 * Turkish, {@code "i".toUpperCase()} gives a dotted capital I, so a valid lower-case filter such as {@code
 * course_hidden} would be refused on a server whose locale happens to be Turkish. The comparison must not depend on
 * the locale of the machine.
 */
class AdminLocaleIndependenceTest {

    private Locale original;

    @BeforeEach
    void useTurkishLocale() {
        original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(original);
    }

    @Test
    void auditActionFilterIsAcceptedInLowerCaseUnderATurkishDefaultLocale() {
        AuditEntryRepository repo = mock(AuditEntryRepository.class);
        when(repo.findAll(any(Specification.class), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new PageImpl<AuditEntryEntity>(List.of()));
        AuditLogService service = new AuditLogService(repo, AdminTestSupport.CLOCK);

        assertDoesNotThrow(() -> service.search(new AuditFilter("course_hidden", null), PageRequest.of(0, 20)));
    }

    @Test
    void reportStatusFilterIsAcceptedInLowerCaseUnderATurkishDefaultLocale() {
        AdminTestSupport t = new AdminTestSupport();
        ContentModeration moderation = mock(ContentModeration.class);
        when(moderation.findReports(eq("DISMISSED"), any())).thenReturn(Page.empty());
        ReportModerationService service = new ReportModerationService(AdminTestSupport.provider(moderation), t.auditLog);

        assertDoesNotThrow(() -> service.list("dismissed", PageRequest.of(0, 20)));
        verify(moderation).findReports(eq("DISMISSED"), any());
    }
}
