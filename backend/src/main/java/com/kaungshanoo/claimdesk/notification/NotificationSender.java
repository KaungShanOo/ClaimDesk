package com.kaungshanoo.claimdesk.notification;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Sends queued emails in batches. A failed send is retried later; it never affects the request that queued it. */
@Component
public class NotificationSender {

    static final int BATCH_SIZE = 20;

    private static final Logger log = LoggerFactory.getLogger(NotificationSender.class);

    private final NotificationRepository notifications;
    private final JavaMailSender mail;
    private final Clock clock;
    private final String from;

    public NotificationSender(
            NotificationRepository notifications, JavaMailSender mail, Clock clock, @Value("${app.mail.from}") String from) {
        this.notifications = notifications;
        this.mail = mail;
        this.clock = clock;
        this.from = from;
    }

    /** Sends one batch of due emails and returns how many went out. */
    @Transactional
    public int sendDue() {
        int sent = 0;
        for (Notification n : notifications.lockDue(clock.instant(), BATCH_SIZE)) {
            try {
                var message = new SimpleMailMessage();
                message.setFrom(from);
                message.setTo(n.getRecipient());
                message.setSubject(n.getSubject());
                message.setText(n.getBody());
                mail.send(message);
                n.markSent(clock.instant());
                sent++;
            } catch (MailException e) {
                n.recordFailure(e.getMessage(), clock.instant());
                log.warn("Email {} failed (attempt {}): {}", n.getId(), n.getAttempts(), e.getMessage());
            }
        }
        return sent;
    }
}
