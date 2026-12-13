package com.project.online_platform.course.exception;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;

/**
 * Tells which database constraint a persistence failure came from, so a service can turn one expected race
 * (for example two requests inserting the same slug) into a business error and let every other failure
 * propagate unchanged.
 * <p>
 * Why this is needed: Spring wraps every constraint failure in the same {@code DataIntegrityViolationException},
 * whether the cause is a unique key, a foreign key or a NOT NULL. Catching that type alone would hide real bugs.
 * Go equivalent: a {@code pgconn.PgError} check such as {@code errors.As(err, &pgErr) && pgErr.ConstraintName == "..."}
 * after the driver returned a generic error.
 */
public final class ConstraintViolations {

    /** PostgreSQL SQLSTATE of a unique violation. */
    private static final String UNIQUE_VIOLATION = "23505";
    /** Guard against a cyclic cause chain; real chains are 3 to 5 deep. */
    private static final int MAX_DEPTH = 20;

    private ConstraintViolations() {
    }

    /**
     * @return true only when some exception in the cause chain is a unique violation of {@code constraintName};
     *         false for any other constraint (foreign key, check, another unique key) or any other error
     */
    public static boolean isUniqueViolationOf(Throwable error, String constraintName) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < MAX_DEPTH; depth++) {
            if (current instanceof ConstraintViolationException hibernate
                    && hibernate.getConstraintName() != null) {
                // Hibernate already parsed the constraint name from the driver message.
                return constraintName.equalsIgnoreCase(hibernate.getConstraintName())
                        && UNIQUE_VIOLATION.equals(hibernate.getSQLState());
            }
            if (current instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())
                    && sql.getMessage() != null && sql.getMessage().contains("\"" + constraintName + "\"")) {
                // Fallback when no Hibernate exception carries the name: PostgreSQL quotes it in the message.
                return true;
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return false;
    }
}
