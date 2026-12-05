package com.select.domain.auth.mail;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class DiscordDemoEmailSenderTest {

    private final GmailEmailSender emailSender = mock(GmailEmailSender.class);
    private final DiscordWebhookEmailSender discordSender = mock(DiscordWebhookEmailSender.class);
    private final TaskExecutor invitationExecutor = mock(TaskExecutor.class);
    private final DiscordDemoEmailSender sender = new DiscordDemoEmailSender(emailSender, discordSender, invitationExecutor);

    @AfterEach
    void clearTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void sendsEmailThenMirrorsToDiscord() {
        sender.send("parent@example.com", "subject", "body");

        var order = inOrder(emailSender, discordSender);
        order.verify(emailSender).send("parent@example.com", "subject", "body");
        order.verify(discordSender).send(null, "subject", "body");
        verifyNoInteractions(invitationExecutor);
    }

    @Test
    void discordFailureDoesNotFailSuccessfullyDeliveredEmail() {
        doThrow(new IllegalStateException("transport details must not escape"))
                .when(discordSender).send(null, "subject", "body");

        assertDoesNotThrow(() -> sender.send("parent@example.com", "subject", "body"));
        verify(emailSender).send("parent@example.com", "subject", "body");
    }

    @Test
    void emailFailureStopsBeforeDiscordMirror() {
        beginTransaction();
        doThrow(new IllegalStateException("smtp failure"))
                .when(emailSender).send("parent@example.com", "subject", "body");

        assertThrows(IllegalStateException.class,
                () -> sender.send("parent@example.com", "subject", "body"));
        TransactionSynchronizationUtils.triggerAfterCommit();
        verifyNoInteractions(discordSender, invitationExecutor);
    }

    @Test
    void invitationQueuesDiscordOnlyAfterCommit() {
        beginTransaction();
        sender.send("parent@example.com", "subject", "body");

        verify(emailSender).send("parent@example.com", "subject", "body");
        verifyNoInteractions(discordSender, invitationExecutor);

        TransactionSynchronizationUtils.triggerAfterCommit();

        var notification = ArgumentCaptor.forClass(Runnable.class);
        verify(invitationExecutor).execute(notification.capture());
        verifyNoInteractions(discordSender);
        notification.getValue().run();
        verify(discordSender).send(null, "subject", "body");
    }

    @Test
    void invitationRollbackDoesNotQueueDiscord() {
        beginTransaction();
        sender.send("parent@example.com", "subject", "body");

        TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        verifyNoInteractions(discordSender, invitationExecutor);
    }

    @Test
    void fullInvitationQueueDoesNotFailCommittedRequest() {
        beginTransaction();
        doThrow(new RejectedExecutionException()).when(invitationExecutor).execute(any(Runnable.class));
        sender.send("parent@example.com", "subject", "body");

        assertDoesNotThrow(TransactionSynchronizationUtils::triggerAfterCommit);
        verifyNoInteractions(discordSender);
    }

    private void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }
}
