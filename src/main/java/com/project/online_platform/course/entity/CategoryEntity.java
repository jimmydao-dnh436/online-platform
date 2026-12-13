package com.project.online_platform.course.entity;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.course.dto.request.CreateCategoryRequest;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "categories")
@NoArgsConstructor 
@AllArgsConstructor 
@Getter 
@Setter 
public class CategoryEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoryStatus status;

    @Column(nullable = false, unique = true, length = 200)
    private String slug;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private UUID createdBy;

    public static final CategoryEntity of (CreateCategoryRequest request)
    {
        CategoryEntity newCategory = new CategoryEntity();
        // newCategory.id = UUID.randomUUID();
        newCategory.title = request.title().trim();
        // The description is optional in the request (only @Size is declared), so a missing one is stored as NULL.
        // A present one is still trimmed as before, which keeps a blank description stored as an empty string.
        newCategory.description = request.description() == null ? null : request.description().trim();
        newCategory.createdAt = Instant.now();
        newCategory.status = request.status();
        //createdBy and Slug is assigned in Category service
        return newCategory;
    }
}
