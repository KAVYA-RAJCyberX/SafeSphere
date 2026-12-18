package com.safesphere.notifications;

public interface NotificationSender {
    String channelName();

    void send(NotificationPayload payload);
}
