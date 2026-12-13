package com.project.online_platform.course.exception;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Which constraint a failure came from: the only input the services use to pick a business error. */
class ConstraintViolationsTest {

    private static final String SLUG = "uk_courses_slug";

    @Test
    void recognisesTheConstraintNameCarriedByHibernate() {
        Throwable error = new DataIntegrityViolationException("x", new ConstraintViolationException("x",
                new SQLException("duplicate key", "23505"), SLUG));

        assertTrue(ConstraintViolations.isUniqueViolationOf(error, SLUG));
    }

    @Test
    void anotherConstraintNameIsNotAMatch() {
        Throwable error = new DataIntegrityViolationException("x", new ConstraintViolationException("x",
                new SQLException("duplicate key", "23505"), "uk_course_team_member"));

        assertFalse(ConstraintViolations.isUniqueViolationOf(error, SLUG));
    }

    @Test
    void fallsBackToTheDriverMessageWhenHibernateGaveNoName() {
        SQLException driver = new SQLException(
                "ERROR: duplicate key value violates unique constraint \"" + SLUG + "\"", "23505");
        Throwable error = new DataIntegrityViolationException("x", driver);

        assertTrue(ConstraintViolations.isUniqueViolationOf(error, SLUG));
    }

    @Test
    void aForeignKeyViolationThatMentionsTheNameIsNotAUniqueViolation() {
        SQLException driver = new SQLException("violates foreign key constraint \"" + SLUG + "\"", "23503");

        assertFalse(ConstraintViolations.isUniqueViolationOf(new DataIntegrityViolationException("x", driver), SLUG));
    }

    @Test
    void anUnrelatedErrorOrNullIsNotAMatch() {
        assertFalse(ConstraintViolations.isUniqueViolationOf(new IllegalStateException("boom"), SLUG));
        assertFalse(ConstraintViolations.isUniqueViolationOf(null, SLUG));
    }
}
