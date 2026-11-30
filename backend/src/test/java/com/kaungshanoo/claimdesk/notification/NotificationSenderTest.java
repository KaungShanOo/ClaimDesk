package com.kaungshanoo.claimdesk.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(MockitoExtension.class)
class NotificationSenderTest {

    @Mock
    NotificationRepository repository;

    @Mock
    JavaMailSender mail;

    final Instant now = Instant.parse("2026-11-30T09:00:00Z");

    @Test
    void aFailedEmailIsScheduledForRetryAndTheRestStillGoOut() {
        var broken = new Notification("broken@example.com", "Hi", "Body", now);
        var fine = new Notification("fine@example.com", "Hi", "Body", now);
        when(repository.lockDue(any(), anyInt())).thenReturn(List.of(broken, fine));
        doThrow(new MailSendException("mailbox unavailable"))
                .when(mail).send(ArgumentMatchers.<SimpleMailMessage>argThat(m -> m.getTo()[0].startsWith("broken")));
        var sender = new NotificationSender(repository, mail, Clock.fixed(now, ZoneOffset.UTC), "ClaimDesk <no-reply@claimdesk.dev>");

        int sent = sender.sendDue();

        assertThat(sent).isEqualTo(1);
        assertThat(fine.getStatus()).isEqualTo(Notification.Status.SENT);
        assertThat(broken.getStatus()).isEqualTo(Notification.Status.PENDING);
        assertThat(broken.getAttempts()).isEqualTo(1);
        assertThat(broken.getNextAttemptAt()).isAfter(now);
        assertThat(broken.getLastError()).contains("mailbox unavailable");
    }
}
