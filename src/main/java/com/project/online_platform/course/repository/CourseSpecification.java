package com.project.online_platform.course.repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CoursePriceType;
import com.project.online_platform.course.entity.CourseStatus;

public final class CourseSpecification {

    private CourseSpecification() {};

    public static Specification<Course> byFilter (CourseFilter f, CourseStatus status)
    {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();

            if (status != null) ps.add(cb.equal(root.get("status"), status));

            if (f.keyword() != null && !f.keyword().isBlank()) {
                String kw = "%" + escapeLike(f.keyword().trim().toLowerCase()) + "%";
                ps.add(cb.like(cb.lower(root.get("title")), kw, '\\'));
            };

            if (f.category() != null) ps.add(cb.equal(root.get("category"), f.category()));

            if (f.priceType() == CoursePriceType.FREE) ps.add(cb.equal(root.get("price"), BigDecimal.ZERO));

            if (f.priceType() == CoursePriceType.PAID) ps.add(cb.greaterThan(root.get("price"), BigDecimal.ZERO));
        
            return cb.and(ps.toArray(Predicate[]::new));
        };
    }
    private static  String escapeLike(String s)
    {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

}
