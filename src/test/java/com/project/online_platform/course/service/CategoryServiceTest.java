/*
package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.repository.CategoryRepository;*/

/*class CategoryServiceTest {

    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final CategoryService service = new CategoryService(categories);

    @Test
    void categoriesAreListedForThePublicFilter() {
        CategoryEntity category = new CategoryEntity();
        category.setId(UUID.randomUUID());
        category.setTitle("Programming");
        category.setSlug("programming");
        category.setStatus(CategoryStatus.PUBLIC);
        when(categories.findAllByStatusOrderByTitleAsc(CategoryStatus.PUBLIC)).thenReturn(List.of(category));

        List<CategoryResponse> response = service.listCategories();

        assertEquals(1, response.size());
        assertEquals(category.getId(), response.get(0).id());
        assertEquals("Programming", response.get(0).title());
        assertEquals("programming", response.get(0).slug());
    }
}
*/