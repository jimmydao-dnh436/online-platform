package com.project.online_platform.course.dto.request;

import java.util.Locale.Category;

import com.project.online_platform.course.entity.CoursePriceType;

public record CourseFilter(String keyword, Category category, CoursePriceType priceType) {
    
}
