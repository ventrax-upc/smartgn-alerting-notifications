package com.ventrax.alerting.notifications.infrastructure.notifications;

import com.ventrax.alerting.notifications.application.outbound.NotificationDispatchResult;
import com.ventrax.alerting.notifications.application.outbound.NotificationMessage;
import com.ventrax.alerting.notifications.domain.model.valueobjects.NotificationChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Slf4j
@Component
@ConditionalOnProperty(name = "smartgn.notifications.mode", havingValue = "live")
public class ResendNotificationAdapter implements NotificationAdapter {

    private final NotificationProperties properties;
    private final RestClient restClient;

    public ResendNotificationAdapter(
            NotificationProperties properties, ProviderHttpClientFactory clientFactory) {
        this.properties = properties;
        this.restClient = clientFactory.create();
    }

    @Override
    public boolean supports(NotificationChannel channel) {
        return channel == NotificationChannel.EMAIL;
    }

    @Override
    public NotificationDispatchResult send(NotificationMessage message) {
        if (isBlank(properties.resend().apiKey()) || isBlank(properties.resend().from())) {
            return NotificationDispatchResult.permanentFailure(
                    "CONFIGURATION", "Resend credentials are not configured");
        }
        var body = Map.of(
                "from", properties.resend().from(),
                "to", List.of(message.recipient()),
                "subject", message.subject(),
                "text", message.body(),
                "tags", List.of(Map.of("name", "smartgn_source", "value", "alerting")));
        try {
            var response = restClient.post()
                    .uri("https://api.resend.com/emails")
                    .headers(headers -> headers.setBearerAuth(properties.resend().apiKey()))
                    .header("Idempotency-Key", "smartgn-notification/" + message.notificationId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(AcceptedEmail.class);
            if (response == null || isBlank(response.id())) {
                return NotificationDispatchResult.indeterminate(
                        "MISSING_PROVIDER_ID", "Resend did not return an email ID");
            }
            return NotificationDispatchResult.accepted(response.id());
        } catch (Exception exception) {
            log.warn("Resend request failed for notification {} ({})",
                    message.notificationId(), exception.getClass().getSimpleName());
            return ProviderErrorMapper.map(exception);
        }
    }

    private record AcceptedEmail(String id) {
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
