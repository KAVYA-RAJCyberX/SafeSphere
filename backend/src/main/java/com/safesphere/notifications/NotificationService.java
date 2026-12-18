package com.safesphere.notifications;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Fans out advisory safety notifications across configured channels (EMAIL, WEBHOOK).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final List<NotificationSender> senders;

    public void notifyAll(NotificationPayload payload) {
        for (NotificationSender sender : senders) {
            try {
                sender.send(payload);
            } catch (Exception ex) {
                log.warn("Notification channel={} failed for incidentId={}: {}",
                        sender.channelName(), payload.incidentId(), ex.getMessage());
            }
        }
    }
}
