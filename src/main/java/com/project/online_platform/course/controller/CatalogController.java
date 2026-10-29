package com.project.online_platform.course.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.dto.request.CourseSort;
import com.project.online_platform.course.dto.response.CourseDetail;
import com.project.online_platform.course.dto.response.CourseSummary;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CoursePriceType;
import com.project.online_platform.course.service.CatalogService;

/** UC-CRS-01 Browse and search catalogue, UC-CRS-02 View course detail. */
@RestController
@RequestMapping(path = "/api/v1/courses")
public class CatalogController {

    private final CatalogService service;

    public CatalogController(CatalogService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<CourseSummary> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) CoursePriceType priceType,
            @RequestParam(defaultValue = "NEWEST") CourseSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.search(new CourseFilter(keyword, categoryId, priceType), sort, page, size);
    }

    @GetMapping("/{slug}")
    public CourseDetail detail(@PathVariable String slug) {
        return service.getPublicBySlug(slug);
    }
}
