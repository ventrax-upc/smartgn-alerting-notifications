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
import org.springframework.util.LinkedMultiValueMap;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

@Slf4j
@Component
@ConditionalOnProperty(name = "smartgn.notifications.mode", havingValue = "live")
public class TwilioNotificationAdapter implements NotificationAdapter {

    private final NotificationProperties properties;
    private final org.springframework.web.client.RestClient restClient;
    private final String callbackUrl;

    public TwilioNotificationAdapter(
            NotificationProperties properties, ProviderHttpClientFactory clientFactory,
            @Value("${PROVIDER_RECEIPTS_ORIGIN:}") String receiptOrigin) {
        this.properties = properties;
        this.restClient = clientFactory.create();
        this.callbackUrl = ProviderReceiptUrls.endpoint(receiptOrigin, "twilio");
    }

    @Override
    public boolean supports(NotificationChannel channel) {
        return channel == NotificationChannel.SMS;
    }

    @Override
    public NotificationDispatchResult send(NotificationMessage message) {
        var twilio = properties.twilio();
        if (isBlank(twilio.accountSid()) || isBlank(twilio.authToken()) || isBlank(twilio.from())) {
            return NotificationDispatchResult.permanentFailure(
                    "CONFIGURATION", "Twilio credentials are not configured");
        }
        var form = new LinkedMultiValueMap<String, String>();
        form.add("To", message.recipient());
        form.add("From", twilio.from());
        form.add("Body", message.subject() + "\n\n" + message.body());
        if (!callbackUrl.isBlank()) {
            form.add("StatusCallback", callbackUrl + "#rc=3&rp=5xx,ct,rt");
        }
        var credentials = twilio.accountSid() + ":" + twilio.authToken();
        var authorization = "Basic " + Base64.getEncoder()
                .encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        try {
            var response = restClient.post()
                    .uri("https://api.twilio.com/2010-04-01/Accounts/{sid}/Messages.json",
                            twilio.accountSid())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
            if (response == null || !(response.get("sid") instanceof String id) || id.isBlank()) {
                return NotificationDispatchResult.indeterminate(
                        "MISSING_PROVIDER_ID", "Twilio did not return a message SID");
            }
            return NotificationDispatchResult.accepted(id);
        } catch (Exception exception) {
            log.warn("Twilio request failed for notification {} ({})",
                    message.notificationId(), exception.getClass().getSimpleName());
            return ProviderErrorMapper.map(exception);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
