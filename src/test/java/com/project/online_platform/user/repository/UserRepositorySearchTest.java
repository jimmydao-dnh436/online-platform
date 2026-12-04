package com.project.online_platform.user.repository;

import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.project.online_platform.user.model.AccountStatus;

/**
 * How {@link UserRepository#searchForAdministration} turns the administrator's text into a LIKE pattern.
 * The query itself runs against PostgreSQL in AccountAdministrationIntegrationTest.
 */
class UserRepositorySearchTest {

    private static final Pageable FIRST_PAGE = PageRequest.of(0, 20);

    // Runs the real default method. The query method it calls is abstract, so the mock only records that call.
    private final UserRepository users = mock(UserRepository.class, CALLS_REAL_METHODS);

    @Test
    void theTextBecomesAContainsPatternWithItsWildcardsEscaped() {
        users.searchForAdministration("  50%_OFF! ", AccountStatus.LOCKED, FIRST_PAGE);

        verify(users).searchByPattern("%50!%!_OFF!!%", AccountStatus.LOCKED, FIRST_PAGE);
    }

    @Test
    void blankOrMissingTextMeansNoFilter() {
        users.searchForAdministration("   ", null, FIRST_PAGE);
        users.searchForAdministration(null, null, FIRST_PAGE);

        verify(users, times(2)).searchByPattern(null, null, FIRST_PAGE);
    }
}
