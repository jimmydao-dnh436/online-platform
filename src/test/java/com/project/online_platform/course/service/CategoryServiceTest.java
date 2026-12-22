package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.project.online_platform.course.dto.request.CreateCategoryRequest;
import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.dto.response.PublicCategoryResponse;
import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.shared.AuditEvent;
import com.project.online_platform.shared.error.ApiException;

/** UC-CRS-01: public category list and administrator category management (no hard delete). */
class CategoryServiceTest {

    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CategoryService service = new CategoryService(categories, events);
    private final UUID admin = UUID.randomUUID();

    private static CategoryEntity category(String title, CategoryStatus status) {
        CategoryEntity category = new CategoryEntity();
        category.setId(UUID.randomUUID());
        category.setTitle(title);
        category.setSlug(title.toLowerCase());
        category.setStatus(status);
        return category;
    }

    /** The JPA provider assigns the id when it persists the row; the mocked repository does it here. */
    private static CategoryEntity withId(CategoryEntity entity) {
        if (entity.getId() == null) {
            entity.setId(UUID.randomUUID());
        }
        return entity;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void categoriesAreListedForThePublicFilterOnlyWhenPublic() {
        CategoryEntity category = category("Programming", CategoryStatus.PUBLIC);
        when(categories.findAllByStatusOrderByTitleAsc(CategoryStatus.PUBLIC)).thenReturn(List.of(category));

        List<PublicCategoryResponse> response = service.listCategories();

        assertEquals(1, response.size());
        assertEquals(category.getId(), response.get(0).id());
        assertEquals("Programming", response.get(0).title());
        assertEquals("programming", response.get(0).slug());
    }

    @Test
    void thereIsNoDeleteCategoryOperationAnymore() {
        // Categories are hidden (PRIVATE), never deleted, so existing courses keep their category row.
        boolean hasDelete = Arrays.stream(CategoryService.class.getDeclaredMethods())
                .map(Method::getName)
                .anyMatch(name -> name.toLowerCase().contains("delete"));

        assertFalse(hasDelete);
    }

    @Test
    void adminListWithoutFilterReturnsBothVisibilitiesSortedByTitleThenId() {
        CategoryEntity publicOne = category("Art", CategoryStatus.PUBLIC);
        CategoryEntity privateOne = category("Music", CategoryStatus.PRIVATE);
        when(categories.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(publicOne, privateOne), PageRequest.of(0, 20), 2));

        PageResponse<CategoryResponse> response = service.listAllForAdmin(null, 0, 20);

        assertEquals(2, response.content().size());
        assertEquals(CategoryStatus.PRIVATE, response.content().get(1).status());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(categories).findAll(pageable.capture());
        assertEquals("title: ASC,id: ASC", pageable.getValue().getSort().toString());
        verify(categories, never()).findAllByStatus(any(), any());
    }

    @Test
    void adminListWithAFilterAsksOnlyForThatVisibility() {
        CategoryEntity privateOne = category("Music", CategoryStatus.PRIVATE);
        when(categories.findAllByStatus(any(CategoryStatus.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(privateOne), PageRequest.of(0, 50), 1));

        PageResponse<CategoryResponse> response = service.listAllForAdmin(CategoryStatus.PRIVATE, -2, 9999);

        assertEquals(1, response.content().size());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(categories).findAllByStatus(any(CategoryStatus.class), pageable.capture());
        // Page index is clamped to 0 and the size to the module maximum, like the instructor course list.
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(50, pageable.getValue().getPageSize());
    }

    @Test
    void changingVisibilityLocksTheRowForUpdateAndStoresTheNewStatus() {
        CategoryEntity category = category("Music", CategoryStatus.PUBLIC);
        when(categories.findByIdForUpdate(category.getId())).thenReturn(Optional.of(category));
        when(categories.save(category)).thenReturn(category);

        CategoryResponse response = service.changeCategoryVisibility(admin, category.getId(), CategoryStatus.PRIVATE);

        assertEquals(CategoryStatus.PRIVATE, response.status());
        verify(categories).findByIdForUpdate(category.getId());
        verify(categories, never()).findById(any());
    }

    @Test
    void changingVisibilityPublishesOneAuditEventWithTheOldAndNewStatus() {
        CategoryEntity category = category("Music", CategoryStatus.PUBLIC);
        when(categories.findByIdForUpdate(category.getId())).thenReturn(Optional.of(category));
        when(categories.save(category)).thenReturn(category);

        service.changeCategoryVisibility(admin, category.getId(), CategoryStatus.PRIVATE);

        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(events).publishEvent(event.capture());
        assertEquals(admin, event.getValue().actorId());
        assertEquals("CATEGORY_VISIBILITY_CHANGED", event.getValue().action());
        assertEquals("CATEGORY", event.getValue().targetType());
        assertEquals(category.getId().toString(), event.getValue().targetId());
        assertEquals(java.util.Map.of("from", "PUBLIC", "to", "PRIVATE"), event.getValue().details());
    }

    @Test
    void createCategoryPublishesAnAuditEventForTheNewCategory() {
        when(categories.saveAndFlush(any(CategoryEntity.class))).thenAnswer(inv -> withId(inv.getArgument(0)));

        CategoryResponse response = service.createCategory(admin,
                new CreateCategoryRequest("Music", null, CategoryStatus.PRIVATE));

        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(events).publishEvent(event.capture());
        assertEquals("CATEGORY_CREATED", event.getValue().action());
        assertEquals(response.id().toString(), event.getValue().targetId());
        assertEquals(admin, event.getValue().actorId());
        assertEquals("Music", event.getValue().details().get("title"));
    }

    @Test
    void changingToTheSameVisibilityWritesNothing() {
        CategoryEntity category = category("Music", CategoryStatus.PRIVATE);
        when(categories.findByIdForUpdate(category.getId())).thenReturn(Optional.of(category));

        CategoryResponse response = service.changeCategoryVisibility(admin, category.getId(), CategoryStatus.PRIVATE);

        assertEquals(CategoryStatus.PRIVATE, response.status());
        verify(categories, never()).save(any());
        org.mockito.Mockito.verifyNoInteractions(events);
    }

    @Test
    void changingVisibilityOfAnUnknownCategoryIsNotFound() {
        UUID unknown = UUID.randomUUID();
        when(categories.findByIdForUpdate(unknown)).thenReturn(Optional.empty());

        assertCode("CATEGORY_NOT_FOUND", () -> service.changeCategoryVisibility(admin, unknown, CategoryStatus.PUBLIC));
    }

    @Test
    void changingVisibilityRequiresATargetStatus() {
        CategoryEntity category = category("Music", CategoryStatus.PUBLIC);
        when(categories.findByIdForUpdate(category.getId())).thenReturn(Optional.of(category));

        assertCode("VALIDATION_ERROR", () -> service.changeCategoryVisibility(admin, category.getId(), null));
    }

    @Test
    void createCategoryUsesAUniqueSlugAndRecordsTheAdmin() {
        when(categories.existsBySlug("data-science")).thenReturn(true);
        when(categories.saveAndFlush(any(CategoryEntity.class))).thenAnswer(inv -> withId(inv.getArgument(0)));

        CategoryResponse response = service.createCategory(admin,
                new CreateCategoryRequest("Data Science", "desc", CategoryStatus.PUBLIC));

        assertEquals("data-science-2", response.slug());
        assertEquals(admin, response.createdBy());
    }

    @Test
    void createCategoryWithoutADescriptionStoresNullInsteadOfFailing() {
        // The request only declares @Size on the description, so omitting it is valid input and must not be a 500.
        when(categories.saveAndFlush(any(CategoryEntity.class))).thenAnswer(inv -> withId(inv.getArgument(0)));

        CategoryResponse response = service.createCategory(UUID.randomUUID(),
                new CreateCategoryRequest("Data Science", null, CategoryStatus.PUBLIC));

        assertNull(response.description());
    }

    @Test
    void createCategoryTrimsAPresentDescriptionAndKeepsABlankOneAsAnEmptyString() {
        when(categories.saveAndFlush(any(CategoryEntity.class))).thenAnswer(inv -> withId(inv.getArgument(0)));

        // Unchanged behaviour: a present description is trimmed, so a blank one is stored as "".
        assertEquals("notes", service.createCategory(UUID.randomUUID(),
                new CreateCategoryRequest("Data Science", "  notes  ", CategoryStatus.PUBLIC)).description());
        assertEquals("", service.createCategory(UUID.randomUUID(),
                new CreateCategoryRequest("Data Science", "   ", CategoryStatus.PUBLIC)).description());
    }

    @Test
    void aCategorySlugRaceBecomesSlugConflict() {
        SQLException driver = new SQLException(
                "duplicate key value violates unique constraint \"uk_categories_slug\"", "23505");
        when(categories.saveAndFlush(any(CategoryEntity.class))).thenThrow(new DataIntegrityViolationException("x",
                new ConstraintViolationException("x", driver, "uk_categories_slug")));

        assertCode("SLUG_CONFLICT", () -> service.createCategory(UUID.randomUUID(),
                new CreateCategoryRequest("Data Science", "desc", CategoryStatus.PUBLIC)));
    }

    @Test
    void anotherConstraintFailureOnCreateCategoryIsRethrownUnchanged() {
        SQLException driver = new SQLException("violates foreign key constraint \"fk_x\"", "23503");
        DataIntegrityViolationException foreignKey = new DataIntegrityViolationException("x",
                new ConstraintViolationException("x", driver, "fk_x"));
        when(categories.saveAndFlush(any(CategoryEntity.class))).thenThrow(foreignKey);

        assertSame(foreignKey, assertThrows(DataIntegrityViolationException.class, () -> service.createCategory(
                UUID.randomUUID(), new CreateCategoryRequest("Data Science", "desc", CategoryStatus.PUBLIC))));
    }
}
