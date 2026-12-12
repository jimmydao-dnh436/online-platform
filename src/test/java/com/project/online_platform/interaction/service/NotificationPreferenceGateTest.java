package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.project.online_platform.interaction.entity.NotificationPreferenceEntity;
import com.project.online_platform.interaction.entity.NotificationType;
import com.project.online_platform.interaction.repository.NotificationPreferenceRepository;
import com.project.online_platform.interaction.service.NotificationPreferenceGate.Audience;

/** Who still gets a switchable notification, and the email copy that follows the commit. */
class NotificationPreferenceGateTest {

    private final NotificationPreferenceRepository repository = mock(NotificationPreferenceRepository.class);
    private final EmailNotifier email = mock(EmailNotifier.class);
    private final NotificationPreferenceGate gate = new NotificationPreferenceGate(repository, email);

    @AfterEach
    void endSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static NotificationPreferenceEntity row(UUID user, boolean deadlines, boolean announcements, boolean mail) {
        return NotificationPreferenceEntity.of(user, deadlines, announcements, mail);
    }

    @Test
    void aUserWithoutARowGetsEveryTypeAndNoEmail() {
        UUID user = UUID.randomUUID();

        Audience audience = gate.audienceFor(List.of(user), NotificationType.DEADLINE_REMINDER);

        assertThat(audience.recipients()).containsExactly(user);
        assertThat(audience.emailRecipients()).isEmpty();
    }

    @Test
    void eachTypeIsSwitchedOffIndependently() {
        UUID noDeadlines = UUID.randomUUID();
        UUID noAnnouncements = UUID.randomUUID();
        when(repository.findAllById(anyIterable())).thenReturn(List.of(
                row(noDeadlines, false, true, false), row(noAnnouncements, true, false, false)));
        List<UUID> all = List.of(noDeadlines, noAnnouncements);

        assertThat(gate.audienceFor(all, NotificationType.DEADLINE_REMINDER).recipients())
                .containsExactly(noAnnouncements);
        assertThat(gate.audienceFor(all, NotificationType.COURSE_ANNOUNCEMENT).recipients())
                .containsExactly(noDeadlines);
    }

    @Test
    void onlyRecipientsWhoEnabledEmailAreInTheEmailList() {
        UUID mail = UUID.randomUUID();
        UUID plain = UUID.randomUUID();
        when(repository.findAllById(anyIterable())).thenReturn(List.of(
                row(mail, true, true, true), row(plain, true, true, false)));

        Audience audience = gate.audienceFor(List.of(mail, plain), NotificationType.COURSE_ANNOUNCEMENT);

        assertThat(audience.recipients()).containsExactly(mail, plain);
        assertThat(audience.emailRecipients()).containsExactly(mail);
    }

    @Test
    void aMutedUserWhoEnabledEmailGetsNoEmailEither() {
        UUID user = UUID.randomUUID();
        when(repository.findAllById(anyIterable())).thenReturn(List.of(row(user, false, true, true)));

        Audience audience = gate.audienceFor(List.of(user), NotificationType.DEADLINE_REMINDER);

        assertThat(audience.recipients()).isEmpty();
        assertThat(audience.emailRecipients()).isEmpty();
    }

    @Test
    void largeRecipientListsAreLookedUpInBatches() {
        List<UUID> many = IntStream.range(0, 1200).mapToObj(i -> UUID.randomUUID()).toList();

        Audience audience = gate.audienceFor(many, NotificationType.COURSE_ANNOUNCEMENT);

        assertThat(audience.recipients()).hasSize(1200);
        verify(repository, org.mockito.Mockito.times(3)).findAllById(anyIterable());
    }

    @Test
    void theEmailIsSentOnlyAfterTheTransactionCommits() {
        UUID user = UUID.randomUUID();
        TransactionSynchronizationManager.initSynchronization();

        gate.emailAfterCommit(new Audience(List.of(user), List.of(user)), NotificationType.DEADLINE_REMINDER,
                "t", "m", "/l");

        verify(email, never()).send(any(), any(), any(), any(), any());
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(email).send(NotificationType.DEADLINE_REMINDER, List.of(user), "t", "m", "/l");
    }

    @Test
    void withoutATransactionTheEmailGoesOutAtOnceAndNobodyOptedInMeansNoCall() {
        UUID user = UUID.randomUUID();

        gate.emailAfterCommit(new Audience(List.of(user), List.of()), NotificationType.COURSE_ANNOUNCEMENT, "t", "m", "/l");
        verify(email, never()).send(any(), any(), any(), any(), any());

        gate.emailAfterCommit(new Audience(List.of(user), List.of(user)), NotificationType.COURSE_ANNOUNCEMENT, "t", "m",
                "/l");
        verify(email).send(NotificationType.COURSE_ANNOUNCEMENT, List.of(user), "t", "m", "/l");
    }

    @Test
    void aFailingEmailAdapterNeverBreaksTheCaller() {
        UUID user = UUID.randomUUID();
        doThrow(new IllegalStateException("smtp down")).when(email).send(any(), any(), any(), any(), any());

        gate.emailAfterCommit(new Audience(List.of(user), List.of(user)), NotificationType.DEADLINE_REMINDER, "t", "m",
                "/l");

        verify(email).send(any(), any(), any(), any(), any());
    }
}
