package com.project.online_platform.course.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;

public interface CategoryRepository extends JpaRepository<CategoryEntity, UUID> {

    List<CategoryEntity> findAllByStatusOrderByTitleAsc(CategoryStatus status);
    boolean existsBySlug(String slug); //it was exexistsBySlug
}
