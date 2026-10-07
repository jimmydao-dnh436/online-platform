package com.project.online_platform.course.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.course.entity.CourseEntity;

public interface CourseRepository extends JpaRepository<CourseEntity, Long> {

    
}
