package com.project.online_platform.course.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.course.entity.Course;

public interface CourseRepository extends JpaRepository<Course, Long> {

    public boolean existsBySlug (String slug);
}
    
