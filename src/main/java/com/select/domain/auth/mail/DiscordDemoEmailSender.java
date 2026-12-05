package com.select.domain.auth.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

import java.util.concurrent.RejectedExecutionException;

/** Sends demo notifications by email and mirrors supported codes to the private demo channel. */
@Component
@Primary
@Profile("discord-demo & !test & !invitation-mysql")
public class DiscordDemoEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(DiscordDemoEmailSender.class);

    private final GmailEmailSender emailSender;
    private final DiscordWebhookEmailSender discordSender;
    private final TaskExecutor notificationExecutor;

    public DiscordDemoEmailSender(
            GmailEmailSender emailSender,
            DiscordWebhookEmailSender discordSender,
            @Qualifier("discordNotificationExecutor") TaskExecutor notificationExecutor
    ) {
        this.emailSender = emailSender;
        this.discordSender = discordSender;
        this.notificationExecutor = notificationExecutor;
    }

    @Override
    public void send(String to, String subject, String body) {
        emailSender.send(to, subject, body);
    }

    @Override
    public void queueDemoCopy(String subject, String body) {
        try {
            notificationExecutor.execute(() -> mirrorToDiscord(subject, body));
        } catch (RejectedExecutionException exception) {
            log.warn("Discord demo notification queue is unavailable");
        }
    }

    private void mirrorToDiscord(String subject, String body) {
        try {
            discordSender.send(null, subject, body);
        } catch (RuntimeException exception) {
            log.warn("Discord demo notification failed after email delivery");
        }
    }
}
