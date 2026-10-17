package com.project.online_platform.course.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.dto.request.CourseSort;
import com.project.online_platform.course.dto.response.CourseDetail;
import com.project.online_platform.course.dto.response.CourseSummary;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.service.CatalogService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;


@RestController 
@RequestMapping(path = "api/v1/courses")
@RequiredArgsConstructor 
public class CatalogController {
    final CatalogService service;
    
    @GetMapping
    public PageResponse<CourseSummary> list 
    (   
        @Valid CourseFilter filter,
        @RequestParam (defaultValue = "NEWEST") CourseSort sort,
        @RequestParam (defaultValue = "0") int page,
        @RequestParam (defaultValue = "20") int size 
    )
    {
        return service.search(filter, sort, page, size);
    }

    @GetMapping("/{slug}")
    public CourseDetail detail(@PathVariable String slug)
    {
        return service.getPublicBySlug(slug);
    }
    
}
