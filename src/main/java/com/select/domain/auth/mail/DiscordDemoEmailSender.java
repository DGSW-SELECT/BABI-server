package com.select.domain.auth.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Sends demo notifications by email and mirrors supported codes to the private demo channel. */
@Component
@Primary
@Profile("discord-demo & !test & !invitation-mysql")
public class DiscordDemoEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(DiscordDemoEmailSender.class);

    private final GmailEmailSender emailSender;
    private final DiscordWebhookEmailSender discordSender;

    public DiscordDemoEmailSender(GmailEmailSender emailSender, DiscordWebhookEmailSender discordSender) {
        this.emailSender = emailSender;
        this.discordSender = discordSender;
    }

    @Override
    public void send(String to, String subject, String body) {
        // Email delivery remains required: do not publish a code that cannot be saved and verified.
        emailSender.send(to, subject, body);

        // Discord is a demo-only mirror. It filters the body and never includes the recipient address.
        // A Discord outage must not make a successfully delivered email unusable.
        try {
            discordSender.send(to, subject, body);
        } catch (RuntimeException exception) {
            log.warn("Discord demo notification failed after email delivery");
        }
    }
}
