package com.project.online_platform.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.project.online_platform.admin.dto.ResolveReportRequest.Decision;
import com.project.online_platform.shared.contract.ContentModeration;
import com.project.online_platform.shared.contract.ContentReportView;
import com.project.online_platform.shared.error.ApiException;

/** UC-ADM-03 Resolve reported content (BR-INT-02). */
class ReportModerationServiceTest {

    private final AdminTestSupport t = new AdminTestSupport();
    private final UUID admin = UUID.randomUUID();
    private final Map<UUID, ContentReportView> reports = new HashMap<>();
    private final ContentModeration moderation = mock(ContentModeration.class);
    private final ReportModerationService service =
            new ReportModerationService(AdminTestSupport.provider(moderation), t.auditLog);

    ReportModerationServiceTest() {
        when(moderation.findReport(any())).thenAnswer(inv -> Optional.ofNullable(reports.get(inv.<UUID>getArgument(0))));
        when(moderation.resolve(any(), anyBoolean(), any(), any())).thenAnswer(inv -> {
            ContentReportView r = reports.get(inv.<UUID>getArgument(0));
            String status = inv.<Boolean>getArgument(1) ? "RESOLVED" : "DISMISSED";
            ContentReportView changed = new ContentReportView(r.id(), r.commentId(), r.commentExcerpt(),
                    r.commentAuthorId(), r.courseId(), r.lessonId(), r.reporterId(), r.reason(), status, r.createdAt(),
                    AdminTestSupport.NOW);
            reports.put(r.id(), changed);
            return changed;
        });
    }

    private UUID openReport() {
        UUID id = UUID.randomUUID();
        reports.put(id, new ContentReportView(id, UUID.randomUUID(), "...", UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), "abuse", "OPEN", AdminTestSupport.NOW, null));
        return id;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void removeContentResolvesTheReport() {
        UUID id = openReport();
        assertEquals("RESOLVED", service.resolve(admin, id, Decision.REMOVE_CONTENT, "insult").status());
        assertEquals("REPORT_RESOLVED", t.lastAudit().getAction());
        assertCode("REPORT_ALREADY_RESOLVED", () -> service.resolve(admin, id, Decision.DISMISS, null));
    }

    @Test
    void aDecidedReportIsNeverDecidedAgainAndLeavesNoSecondAuditEntry() {
        UUID id = openReport();
        service.resolve(admin, id, Decision.DISMISS, "fine");
        assertEquals(1, t.auditRows.size());

        assertCode("REPORT_ALREADY_RESOLVED", () -> service.resolve(admin, id, Decision.REMOVE_CONTENT, null));
        assertCode("REPORT_ALREADY_RESOLVED", () -> service.resolve(admin, id, Decision.DISMISS, null));

        // The stored decision is unchanged, the Interaction module was asked once, and nothing more was audited.
        assertEquals("DISMISSED", reports.get(id).status());
        assertEquals(1, t.auditRows.size());
        verify(moderation, times(1)).resolve(any(), anyBoolean(), any(), any());
    }

    @Test
    void aLostRaceFromTheInteractionModuleIsAnErrorWithoutAnAuditEntry() {
        UUID id = openReport();
        // The report looked OPEN when read, but another administrator committed first.
        // doThrow().when(): a when(...) stub would first call the existing answer with null arguments.
        org.mockito.Mockito.doThrow(
                new ApiException(org.springframework.http.HttpStatus.CONFLICT, "REPORT_ALREADY_RESOLVED", "lost"))
                .when(moderation).resolve(any(), anyBoolean(), any(), any());

        assertCode("REPORT_ALREADY_RESOLVED", () -> service.resolve(admin, id, Decision.REMOVE_CONTENT, null));

        assertTrue(t.auditRows.isEmpty());
    }

    @Test
    void dismissKeepsTheContent() {
        assertEquals("DISMISSED", service.resolve(admin, openReport(), Decision.DISMISS, null).status());
        assertEquals("REPORT_DISMISSED", t.lastAudit().getAction());
    }

    @Test
    void errors() {
        assertCode("REPORT_NOT_FOUND", () -> service.get(UUID.randomUUID()));
        assertCode("VALIDATION_ERROR", () -> service.list("WHATEVER", null));
        assertCode("FEATURE_NOT_READY",
                () -> new ReportModerationService(AdminTestSupport.provider(null), t.auditLog).get(UUID.randomUUID()));
    }
}
