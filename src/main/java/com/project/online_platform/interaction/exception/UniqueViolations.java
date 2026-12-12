package com.project.online_platform.interaction.exception;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;

/**
 * Tells whether a persistence failure is the unique violation of one named index, so a service can turn that one
 * expected race (two identical reports submitted at once) into a business error and let every other failure
 * propagate unchanged.
 * <p>
 * Spring wraps every constraint failure (unique, foreign key, NOT NULL) in the same
 * {@code DataIntegrityViolationException}; catching that type alone would hide real bugs. The Course module has the
 * same helper ({@code ConstraintViolations}), but its package is internal to that module, so Interaction keeps its
 * own small copy instead of reaching across the module boundary.
 * Go equivalent: {@code errors.As(err, &pgErr) && pgErr.ConstraintName == "..."}.
 */
public final class UniqueViolations {

    /** PostgreSQL SQLSTATE of a unique violation. */
    private static final String UNIQUE_VIOLATION = "23505";
    /** Guard against a cyclic cause chain; real chains are 3 to 5 deep. */
    private static final int MAX_DEPTH = 20;

    private UniqueViolations() {
    }

    /** True only when some exception in the cause chain is a unique violation of {@code constraintName}. */
    public static boolean isViolationOf(Throwable error, String constraintName) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < MAX_DEPTH; depth++) {
            if (current instanceof ConstraintViolationException hibernate && hibernate.getConstraintName() != null) {
                // Hibernate already parsed the index name from the driver message.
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
