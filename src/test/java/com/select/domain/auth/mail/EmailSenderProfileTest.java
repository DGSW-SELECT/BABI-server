package com.select.domain.auth.mail;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;

class EmailSenderProfileTest {
    private AnnotationConfigApplicationContext context(boolean webhook) {
        return context(webhook, "local", "discord-demo");
    }
    private AnnotationConfigApplicationContext context(boolean webhook, String... profiles) {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.getEnvironment().setActiveProfiles(profiles);
        ctx.getEnvironment().getPropertySources().remove("systemEnvironment");
        ctx.getEnvironment().getPropertySources().remove("systemProperties");
        ctx.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", webhook
                ? Map.of("DISCORD_WEBHOOK_URL", "https://discord.com/api/webhooks/123/test_token") : Map.of()));
        ctx.registerBean(ObjectMapper.class, () -> new ObjectMapper());
        ctx.registerBean(org.springframework.mail.javamail.JavaMailSender.class, () -> org.mockito.Mockito.mock(org.springframework.mail.javamail.JavaMailSender.class));
        ctx.register(DiscordWebhookSettings.class, DiscordWebhookEmailSender.class, DiscordDemoEmailSender.class);
        ctx.register(DiscordDemoMailConfiguration.class);
        ctx.register(SmtpEmailSender.class);
        return ctx;
    }
    @Test void ordinaryProfilesUseSmtpSender() {
        for (String profile : java.util.List.of("local", "aws", "prod")) {
            try (var ctx = context(false, profile)) {
                ctx.refresh();
                assertEquals(1, ctx.getBeansOfType(EmailSender.class).size());
                assertInstanceOf(SmtpEmailSender.class, ctx.getBean(EmailSender.class));
            }
        }
    }
    @Test void discordDemoUsesSmtpAndDiscordWithCombinedSenderAsPrimary() {
        try (var ctx = context(true)) {
            ctx.refresh();
            assertEquals(3, ctx.getBeansOfType(EmailSender.class).size());
            assertNotNull(ctx.getBean(SmtpEmailSender.class));
            assertNotNull(ctx.getBean(DiscordWebhookEmailSender.class));
            assertInstanceOf(DiscordDemoEmailSender.class, ctx.getBean(EmailSender.class));
        }
    }
    @Test void smtpFromUsesExplicitAddressOrFallsBackToExistingGmailUsername() {
        for (String[] profiles : new String[][]{{"local"}, {"aws"}, {"aws", "discord-demo"}}) {
            assertFrom(profiles, Map.of("spring.mail.username", "resend", "MAIL_FROM", "babi@example.invalid"),
                    "babi@example.invalid");
            assertFrom(profiles, Map.of("spring.mail.username", "sender@example.invalid"), "sender@example.invalid");
        }
    }

    private void assertFrom(String[] profiles, Map<String, Object> settings, String expectedFrom) {
        try (var ctx = context(true, profiles)) {
            ctx.getEnvironment().getPropertySources().addFirst(new MapPropertySource("smtp", settings));
            ctx.refresh();
            ctx.getBean(EmailSender.class).send("recipient@example.invalid", "subject", "body");
            var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
            verify(ctx.getBean(JavaMailSender.class)).send(message.capture());
            assertEquals(expectedFrom, message.getValue().getFrom());
        }
    }

    @Test void missingWebhookFailsStartupClearly() {
        try (var ctx = context(false)) {
            Throwable failure = assertThrows(RuntimeException.class, ctx::refresh);
            boolean namedSetting = false;
            while (failure != null) {
                if (String.valueOf(failure.getMessage()).contains("DISCORD_WEBHOOK_URL")) namedSetting = true;
                failure = failure.getCause();
            }
            assertTrue(namedSetting);
        }
    }
}
