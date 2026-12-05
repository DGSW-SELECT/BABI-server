package com.select.domain.auth.mail;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class DiscordDemoEmailSenderTest {

    private final GmailEmailSender emailSender = mock(GmailEmailSender.class);
    private final DiscordWebhookEmailSender discordSender = mock(DiscordWebhookEmailSender.class);
    private final DiscordDemoEmailSender sender = new DiscordDemoEmailSender(emailSender, discordSender);

    @Test
    void sendsEmailThenMirrorsToDiscord() {
        sender.send("parent@example.com", "subject", "body");

        verify(emailSender).send("parent@example.com", "subject", "body");
        verify(discordSender).send("parent@example.com", "subject", "body");
    }

    @Test
    void discordFailureDoesNotFailSuccessfullyDeliveredEmail() {
        doThrow(new IllegalStateException("transport details must not escape"))
                .when(discordSender).send("parent@example.com", "subject", "body");

        assertDoesNotThrow(() -> sender.send("parent@example.com", "subject", "body"));
        verify(emailSender).send("parent@example.com", "subject", "body");
    }

    @Test
    void emailFailureStopsBeforeDiscordMirror() {
        doThrow(new IllegalStateException("smtp failure"))
                .when(emailSender).send("parent@example.com", "subject", "body");

        assertThrows(IllegalStateException.class,
                () -> sender.send("parent@example.com", "subject", "body"));
        verifyNoInteractions(discordSender);
    }
}
