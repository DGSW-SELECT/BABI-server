package com.select.domain.auth.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.RejectedExecutionException;

/** Sends demo notifications by email and mirrors supported codes to the private demo channel. */
@Component
@Primary
@Profile("discord-demo & !test & !invitation-mysql")
public class DiscordDemoEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(DiscordDemoEmailSender.class);

    private final GmailEmailSender emailSender;
    private final DiscordWebhookEmailSender discordSender;
    private final TaskExecutor invitationExecutor;

    public DiscordDemoEmailSender(
            GmailEmailSender emailSender,
            DiscordWebhookEmailSender discordSender,
            @Qualifier("discordInvitationExecutor") TaskExecutor invitationExecutor
    ) {
        this.emailSender = emailSender;
        this.discordSender = discordSender;
        this.invitationExecutor = invitationExecutor;
    }

    @Override
    public void send(String to, String subject, String body) {
        // Email delivery remains required: do not publish a code that cannot be saved and verified.
        emailSender.send(to, subject, body);

        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            mirrorToDiscord(subject, body);
            return;
        }

        // The invitation workflow keeps the baby row locked during SMTP delivery.
        // Submit the Discord notification only after the transaction releases that lock.
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            log.warn("Discord demo notification skipped because transaction synchronization is unavailable");
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    invitationExecutor.execute(() -> mirrorToDiscord(subject, body));
                } catch (RejectedExecutionException exception) {
                    log.warn("Discord demo notification queue rejected an invitation");
                }
            }
        });
    }

    private void mirrorToDiscord(String subject, String body) {
        try {
            discordSender.send(null, subject, body);
        } catch (RuntimeException exception) {
            log.warn("Discord demo notification failed after email delivery");
        }
    }
}
