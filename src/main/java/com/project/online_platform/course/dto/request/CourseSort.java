package com.project.online_platform.course.dto.request;


import org.springframework.data.domain.Sort;


public enum CourseSort {
    NEWEST("publishedAt", Sort.Direction.DESC),
    LATEST("publishedAt", Sort.Direction.ASC),
    PRICE_ASC("price", Sort.Direction.ASC),
    PRICE_DESC("price", Sort.Direction.DESC);

    private final Sort sort;

    CourseSort(String field, Sort.Direction dir)
    {
        this.sort = Sort.by(dir, field)/*.and(Sort.by("id"))*/;
    }
    
    public Sort toSort() { return this.sort; }  
}

