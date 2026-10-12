package com.project.online_platform.course.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity 
@Table (
    name = "Lessons",
    uniqueConstraints ={
        @UniqueConstraint (
            columnNames = {"id_section","position"}
        )
    }
)
@Setter 
@Getter
@NoArgsConstructor 
public class Lesson {
    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne (fetch = FetchType.LAZY)
    @JoinColumn (name = "id_section", nullable = false)
    private Section section;

    @Column (length = 200, nullable =  false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column (nullable = false)
    private ContentType contentType;

    @Column(length = 500)
    private String contentUrl;

    @Column (columnDefinition = "TEXT")
    private String content;

    private Integer durationSeconds;
    
    @Min(1)
    @Column(nullable = false)
    private Integer position;
    
}
