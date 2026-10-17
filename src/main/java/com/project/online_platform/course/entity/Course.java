package com.project.online_platform.course.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.*;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity 
@Table (name= "courses")
@Setter 
@Getter 
@NoArgsConstructor 
public class Course {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne (fetch = FetchType.LAZY)
    @JoinColumn (name = "category_id", nullable =false)
    private Category category;

    // @ManyToOne(fetch = FetchType.LAZY)
    // @JoinColumn(name = "instructor_id", nullable = false)
    // private User instructor;
    @NotBlank
    @Column (nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    private String thumbnailUrl; 

    @DecimalMin("0.00")
    @Column (nullable = false, precision = 12,scale =2 )
    private BigDecimal price = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column (nullable = false)
    private CourseStatus status= CourseStatus.DRAFT;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime publishedAt;
    private LocalDateTime rejectedAt;

    @Column(nullable = false, unique = true, length = 200)
    private String slug;
    
}
