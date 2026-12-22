package com.project.online_platform.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ApiExceptionTest {

    /** A business answer is not a fault: no stack trace is captured, so a flood of refused requests stays cheap. */
    @Test
    void capturesNoStackTrace() {
        ApiException error = new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "refused");

        assertThat(error.getStackTrace()).isEmpty();
        assertThat(error.getMessage()).isEqualTo("refused");
    }
}
