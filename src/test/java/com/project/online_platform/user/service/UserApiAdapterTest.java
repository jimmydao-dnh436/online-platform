package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.repository.UserRepository;

/** Query behaviour (ACTIVE, LOCKED, deleted) is checked on PostgreSQL in UserApiIntegrationTest. */
@ExtendWith(MockitoExtension.class)
class UserApiAdapterTest {

    @Mock
    private UserRepository users;
    @InjectMocks
    private UserApiAdapter adapter;

    @Test
    void nullInputReturnsEmptySetWithoutQuerying() {
        assertThat(adapter.activeUserIds(null)).isEmpty();

        verifyNoInteractions(users);
    }

    @Test
    void emptyInputReturnsEmptySetWithoutQuerying() {
        assertThat(adapter.activeUserIds(List.of())).isEmpty();

        verifyNoInteractions(users);
    }

    @Test
    void inputWithOnlyNullsDoesNotQuery() {
        assertThat(adapter.activeUserIds(Arrays.asList((UUID) null, null))).isEmpty();

        verifyNoInteractions(users);
    }

    @Test
    void returnsWhatTheRepositoryFindsForActiveAccounts() {
        UUID active = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        when(users.findIdsByIdInAndStatus(any(), eq(AccountStatus.ACTIVE))).thenReturn(List.of(active));

        assertThat(adapter.activeUserIds(List.of(active, other))).containsExactly(active);
    }

    @Test
    void duplicateIdsAreSentOnce() {
        UUID id = UUID.randomUUID();
        when(users.findIdsByIdInAndStatus(any(), eq(AccountStatus.ACTIVE))).thenReturn(List.of(id));

        assertThat(adapter.activeUserIds(List.of(id, id, id))).containsExactly(id);

        ArgumentCaptor<Collection<UUID>> sent = ArgumentCaptor.captor();
        verify(users).findIdsByIdInAndStatus(sent.capture(), eq(AccountStatus.ACTIVE));
        assertThat(sent.getValue()).containsExactly(id);
    }

    @Test
    void listsOverOneThousandIdsAreSplitIntoChunksOfAtMostOneThousand() {
        List<UUID> ids = IntStream.range(0, 2500).mapToObj(i -> UUID.randomUUID()).toList();
        // Every id is reported active, so the result must be the union of all chunks.
        when(users.findIdsByIdInAndStatus(any(), eq(AccountStatus.ACTIVE)))
                .thenAnswer(call -> new ArrayList<>(call.<Collection<UUID>>getArgument(0)));

        Set<UUID> active = adapter.activeUserIds(ids);

        assertThat(active).hasSize(2500).containsAll(ids);
        ArgumentCaptor<Collection<UUID>> sent = ArgumentCaptor.captor();
        verify(users, times(3)).findIdsByIdInAndStatus(sent.capture(), eq(AccountStatus.ACTIVE));
        assertThat(sent.getAllValues()).extracting(Collection::size).containsExactly(1000, 1000, 500);
    }

    @Test
    void exactlyOneThousandIdsUseASingleQuery() {
        List<UUID> ids = IntStream.range(0, 1000).mapToObj(i -> UUID.randomUUID()).toList();
        when(users.findIdsByIdInAndStatus(any(), eq(AccountStatus.ACTIVE))).thenReturn(List.of());

        assertThat(adapter.activeUserIds(ids)).isEmpty();

        verify(users, times(1)).findIdsByIdInAndStatus(any(), eq(AccountStatus.ACTIVE));
    }

    @Test
    void isActiveIsTrueWhenTheRepositoryFindsTheAccount() {
        UUID id = UUID.randomUUID();
        when(users.findIdsByIdInAndStatus(List.of(id), AccountStatus.ACTIVE)).thenReturn(List.of(id));

        assertThat(adapter.isActive(id)).isTrue();
    }

    @Test
    void isActiveIsFalseWhenTheRepositoryFindsNothing() {
        UUID id = UUID.randomUUID();
        when(users.findIdsByIdInAndStatus(List.of(id), AccountStatus.ACTIVE)).thenReturn(List.of());

        assertThat(adapter.isActive(id)).isFalse();
    }

    @Test
    void isActiveIsFalseForNullWithoutQuerying() {
        assertThat(adapter.isActive(null)).isFalse();

        verifyNoInteractions(users);
    }

    @Test
    void displayNamesOfNullOrEmptyInputReturnEmptyMapWithoutQuerying() {
        assertThat(adapter.displayNames(null)).isEmpty();
        assertThat(adapter.displayNames(List.of())).isEmpty();

        verifyNoInteractions(users);
    }

    @Test
    void displayNamesAreFetchedInOneQueryPerChunkWithoutDuplicatesOrNulls() {
        UUID id = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UserRepository.DisplayNameRow row = org.mockito.Mockito.mock(UserRepository.DisplayNameRow.class);
        when(row.getId()).thenReturn(id);
        when(row.getDisplayName()).thenReturn("Ada Lovelace");
        when(users.findDisplayNamesByIdIn(List.of(id, other))).thenReturn(List.of(row));

        assertThat(adapter.displayNames(Arrays.asList(id, null, other, id))).containsExactly(
                org.assertj.core.api.Assertions.entry(id, "Ada Lovelace"));
    }
}
