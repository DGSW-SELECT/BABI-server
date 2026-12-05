package com.select.domain.auth.mail;

public interface EmailSender {
    void send(String to, String subject, String body);

    /** Queues the optional demo copy once the code can be used. */
    default void queueDemoCopy(String subject, String body) {
    }
}
