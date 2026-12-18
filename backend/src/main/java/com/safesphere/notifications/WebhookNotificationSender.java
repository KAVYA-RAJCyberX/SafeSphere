package com.safesphere.notifications;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Webhook notification sender using JDK 21 HttpClient.
 * Dispatches JSON payloads when a webhook URL is configured.
 */
@Slf4j
@Component
public class WebhookNotificationSender implements NotificationSender {

    private final String webhookUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public WebhookNotificationSender(
            ObjectMapper objectMapper,
            @Value("${safesphere.notifications.webhook.url:}") String webhookUrl
    ) {
        this.objectMapper = objectMapper;
        this.webhookUrl = webhookUrl;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public String channelName() {
        return "WEBHOOK";
    }

    @Override
    public void send(NotificationPayload payload) {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            log.debug("WEBHOOK notification skipped (no webhook URL configured): incidentId={}", payload.incidentId());
            return;
        }
        try {
            String body = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            log.info("WEBHOOK notification dispatched: incidentId={} status={}", payload.incidentId(), response.statusCode());
        } catch (Exception ex) {
            log.warn("WEBHOOK notification failed: incidentId={} error={}", payload.incidentId(), ex.getMessage());
        }
    }
}
