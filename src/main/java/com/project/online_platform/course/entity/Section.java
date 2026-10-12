package com.project.online_platform.course.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity 
@Table(
    name = "Sections",
    uniqueConstraints = {
        @UniqueConstraint (
            columnNames = {"course_id", "position"}
        )
    }
)
@Setter 
@Getter 
@NoArgsConstructor 

public class Section {
    @Id
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne (fetch = FetchType.LAZY)
    @JoinColumn (name = "course_id", nullable = false)
    private Course course;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private  Integer position;

}
