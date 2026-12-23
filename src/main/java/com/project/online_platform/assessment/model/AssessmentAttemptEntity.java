package com.project.online_platform.assessment.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "assessment_attempts")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentAttemptEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "assessment_id", nullable = false)
    private UUID assessmentId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AttemptStatus status = AttemptStatus.IN_PROGRESS;

    @Column(name = "is_offline_sync", nullable = false)
    private boolean offlineSync = false;

    @Column(name = "local_attempt_id")
    private UUID localAttemptId;

    @Column(name = "score", precision = 6, scale = 2)
    private BigDecimal score;

    /** When the attempt began. An offline practice record carries the time reported by the device. */
    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "deadline_at")
    private Instant deadlineAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    /**
     * Read-only on purpose: the draft columns are written only by the native statements of the repository (one
     * conditional UPDATE per autosave). If Hibernate wrote them too, a submit holding an older copy of this entity
     * would overwrite a newer draft with its stale values.
     */
    @Column(name = "draft_revision", nullable = false, insertable = false, updatable = false)
    private int draftRevision;

    @Column(name = "draft_saved_at", insertable = false, updatable = false)
    private Instant draftSavedAt;

    /** True when the expiry job, not the student, submitted this attempt after its deadline. */
    @Column(name = "auto_submitted", nullable = false)
    private boolean autoSubmitted = false;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** Not {@code @CreationTimestamp}: that one overwrites a value the caller has set. */
    @PrePersist
    void startNowUnlessSet() {
        if (startedAt == null) {
            startedAt = Instant.now();
        }
    }
}