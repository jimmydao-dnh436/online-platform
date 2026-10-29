package com.project.online_platform.course.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.course.entity.Category;
import com.project.online_platform.course.entity.CategoryStatus;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    List<Category> findAllByStatusOrderByTitleAsc(CategoryStatus status);
}
