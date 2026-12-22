package com.project.online_platform.course.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;

public final class CourseSpecification {

    private CourseSpecification() {
    }

    /** Public catalogue: keyword, category and level filters plus the requested status. */
    public static Specification<Course> byFilter(CourseFilter filter, CourseStatus status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            addKeyword(predicates, root, cb, filter == null ? null : filter.keyword());

            if (filter != null && filter.categoryId() != null) {
                predicates.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
            }

            if (filter != null && filter.level() != null) {
                predicates.add(cb.equal(root.get("level"), filter.level()));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** Public catalogue only: courses of a PRIVATE category are not listed. */
    public static Specification<Course> inPublicCategory() {
        return (root, query, cb) -> cb.equal(root.get("category").get("status"), CategoryStatus.PUBLIC);
    }

    /** Instructor course list (FR-CRS-12): only the courses of one owner, optional keyword and status. */
    public static Specification<Course> byInstructor(UUID instructorId, String keyword, CourseStatus status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("instructorId"), instructorId));

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            addKeyword(predicates, root, cb, keyword);

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addKeyword(List<Predicate> predicates, Root<Course> root, CriteriaBuilder cb,
            String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return;
        }
        String pattern = "%" + escapeLike(keyword.trim().toLowerCase(Locale.ROOT)) + "%";
        predicates.add(cb.or(
                cb.like(cb.lower(root.get("title")), pattern, '\\'),
                cb.like(cb.lower(root.get("description")), pattern, '\\')));
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
