package com.project.online_platform.course.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "courses")
@NoArgsConstructor 
@AllArgsConstructor 
@Getter 
@Setter 
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private CategoryEntity category;

    // Only the account id is stored (account module); no entity join across modules.
    @Column(name = "instructor_id", nullable = false)
    private UUID instructorId;

    @NotBlank
    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "sub_title",length = 200)
    private String subtitle;

    @Column(nullable = false, unique = true, length = 200)
    private String slug;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(columnDefinition = "TEXT")
    private String requirements;

    @Column(length = 500)
    private String thumbnailUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CourseLevel level = CourseLevel.BEGINNER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CourseStatus status = CourseStatus.DRAFT;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;
    private Instant publishedAt;

    /**
     * Optimistic-lock counter. Hibernate adds {@code AND version = ?} to every UPDATE and increments the value
     * when the row really changes, so an UPDATE built from a stale copy matches 0 rows and fails.
     * Go equivalent: {@code UPDATE ... SET version = version + 1 WHERE id = ? AND version = ?} checked for
     * {@code RowsAffected == 1}.
     */
    @Version
    private long version;

    /** Set by the administrator moderation flow (hide) and cleared on restore; the owner flow only reads it. */
    @Column(name = "hidden_by_admin", nullable = false)
    private boolean hiddenByAdmin;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
