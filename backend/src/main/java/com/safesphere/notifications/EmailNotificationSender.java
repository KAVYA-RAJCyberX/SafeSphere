package com.safesphere.notifications;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Email notification sender. Logs delivery intent in dev and provides a single
 * extension point for SMTP/SES integration.
 */
@Slf4j
@Component
public class EmailNotificationSender implements NotificationSender {

    private final boolean enabled;

    public EmailNotificationSender(@Value("${safesphere.notifications.email.enabled:true}") boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public String channelName() {
        return "EMAIL";
    }

    @Override
    public void send(NotificationPayload payload) {
        if (!enabled) {
            return;
        }
        log.info("EMAIL notification queued: tenantId={} incidentId={} to={} subject={}",
                payload.tenantId(), payload.incidentId(), payload.recipientEmail(), payload.subject());
    }
}
