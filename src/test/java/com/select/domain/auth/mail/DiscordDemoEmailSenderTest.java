package com.select.domain.auth.mail;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.task.TaskExecutor;

import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class DiscordDemoEmailSenderTest {

    private final GmailEmailSender emailSender = mock(GmailEmailSender.class);
    private final DiscordWebhookEmailSender discordSender = mock(DiscordWebhookEmailSender.class);
    private final TaskExecutor executor = mock(TaskExecutor.class);
    private final DiscordDemoEmailSender sender = new DiscordDemoEmailSender(emailSender, discordSender, executor);

    @Test
    void sendsGmailWithoutQueuingDiscord() {
        sender.send("parent@example.com", "subject", "body");

        verify(emailSender).send("parent@example.com", "subject", "body");
        verifyNoInteractions(discordSender, executor);
    }

    @Test
    void propagatesGmailFailure() {
        doThrow(new IllegalStateException("smtp failure"))
                .when(emailSender).send("parent@example.com", "subject", "body");

        assertThrows(IllegalStateException.class,
                () -> sender.send("parent@example.com", "subject", "body"));
        verifyNoInteractions(discordSender, executor);
    }

    @Test
    void queuesDiscordWithoutWaitingForDelivery() {
        sender.queueDemoCopy("subject", "body");

        var notification = ArgumentCaptor.forClass(Runnable.class);
        verify(executor).execute(notification.capture());
        verifyNoInteractions(discordSender);
        notification.getValue().run();
        verify(discordSender).send(null, "subject", "body");
    }

    @Test
    void handlesDiscordFailureOnWorker() {
        doThrow(new IllegalStateException("transport details must not escape"))
                .when(discordSender).send(null, "subject", "body");
        sender.queueDemoCopy("subject", "body");

        var notification = ArgumentCaptor.forClass(Runnable.class);
        verify(executor).execute(notification.capture());
        assertDoesNotThrow(notification.getValue()::run);
    }

    @Test
    void discardsDiscordCopyWhenQueueRejectsIt() {
        doThrow(new RejectedExecutionException()).when(executor).execute(any(Runnable.class));

        assertDoesNotThrow(() -> sender.queueDemoCopy("subject", "body"));
        verifyNoInteractions(discordSender);
    }
}
