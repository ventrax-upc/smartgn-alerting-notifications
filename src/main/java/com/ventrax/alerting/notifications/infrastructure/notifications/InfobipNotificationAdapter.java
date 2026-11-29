package com.ventrax.alerting.notifications.infrastructure.notifications;

import com.ventrax.alerting.notifications.application.outbound.NotificationDispatchResult;
import com.ventrax.alerting.notifications.application.outbound.NotificationMessage;
import com.ventrax.alerting.notifications.domain.model.valueobjects.NotificationChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@ConditionalOnProperty(name = "smartgn.notifications.mode", havingValue = "live")
public class InfobipNotificationAdapter implements NotificationAdapter {

    private final NotificationProperties properties;
    private final org.springframework.web.client.RestClient restClient;
    private final String callbackUrl;

    public InfobipNotificationAdapter(
            NotificationProperties properties, ProviderHttpClientFactory clientFactory,
            @Value("${PROVIDER_RECEIPTS_ORIGIN:}") String receiptOrigin) {
        this.properties = properties;
        this.restClient = clientFactory.create();
        this.callbackUrl = ProviderReceiptUrls.endpoint(receiptOrigin, "infobip");
    }

    @Override
    public boolean supports(NotificationChannel channel) {
        return channel == NotificationChannel.WHATSAPP;
    }

    @Override
    public NotificationDispatchResult send(NotificationMessage message) {
        var infobip = properties.infobip();
        if (isBlank(infobip.baseUrl()) || isBlank(infobip.apiKey())
                || isBlank(infobip.whatsappFrom()) || isBlank(infobip.templateName())
                || isBlank(infobip.templateLanguage())) {
            return NotificationDispatchResult.permanentFailure(
                    "CONFIGURATION", "Infobip credentials are not configured");
        }
        var baseUrl = infobip.baseUrl().replaceAll("/+$", "");
        var content = Map.of(
                "templateName", infobip.templateName(),
                "language", infobip.templateLanguage(),
                "templateData", Map.of("body", Map.of("placeholders",
                        List.of(templateValue(message.subject()), templateValue(message.body())))));
        var outbound = new java.util.LinkedHashMap<String, Object>();
        outbound.put("from", internationalNumber(infobip.whatsappFrom()));
        outbound.put("to", internationalNumber(message.recipient()));
        outbound.put("content", content);
        if (!callbackUrl.isBlank()) {
            outbound.put("notifyUrl", callbackUrl);
            outbound.put("callbackData", "smartgn-alerting");
        }
        var body = Map.of("messages", List.of(outbound));
        try {
            var base = URI.create(baseUrl);
            if (!"https".equalsIgnoreCase(base.getScheme()) || base.getHost() == null
                    || base.getRawUserInfo() != null || !base.getRawPath().isEmpty()
                    || base.getRawQuery() != null || base.getRawFragment() != null) {
                return NotificationDispatchResult.permanentFailure(
                        "CONFIGURATION", "Infobip requires an HTTPS account base URL");
            }
            var response = restClient.post()
                    .uri(base.resolve("/whatsapp/1/message/template"))
                    .header(HttpHeaders.AUTHORIZATION, "App " + infobip.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (response != null && response.get("messages") instanceof List<?> messages
                    && messages.size() == 1 && messages.getFirst() instanceof Map<?, ?> first
                    && first.get("status") instanceof Map<?, ?> status
                    && status.get("groupId") instanceof Number group) {
                switch (group.intValue()) {
                    case 1, 3:
                        if (first.get("messageId") instanceof String id && !id.isBlank()) {
                            return NotificationDispatchResult.accepted(id);
                        }
                        break;
                    case 2, 4, 5:
                        return NotificationDispatchResult.permanentFailure(
                                "INFOBIP_STATUS_" + group.intValue(), "Infobip did not accept the message");
                    default:
                        break;
                }
            }
            return NotificationDispatchResult.indeterminate(
                    "MISSING_PROVIDER_ACKNOWLEDGMENT", "Infobip did not return an accepted message ID");
        } catch (Exception exception) {
            log.warn("Infobip request failed for notification {} ({})",
                    message.notificationId(), exception.getClass().getSimpleName());
            return ProviderErrorMapper.map(exception);
        }
    }

    private String internationalNumber(String value) {
        return value.startsWith("+") ? value.substring(1) : value;
    }

    private String templateValue(String value) {
        return value.replaceAll("\\s+", " ").strip();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
