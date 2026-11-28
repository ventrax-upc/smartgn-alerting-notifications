package com.ventrax.alerting.notifications.infrastructure.notifications;

import com.ventrax.alerting.notifications.application.outbound.NotificationDispatchResult;
import com.ventrax.alerting.notifications.application.outbound.NotificationMessage;
import com.ventrax.alerting.notifications.domain.model.valueobjects.NotificationChannel;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ResendNotificationAdapterTest {
    @Test
    void retriesRateLimitWithSameKeyAndRecordsProviderAcceptance() {
        var properties = new NotificationProperties("live", true, 1000, 10, 5,
                new NotificationProperties.Resend("test-key", "alerts@example.test"), null, null);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var factory = mock(ProviderHttpClientFactory.class);
        when(factory.create()).thenReturn(builder.build());
        var adapter = new ResendNotificationAdapter(properties, factory);
        var message = new NotificationMessage(42L, 17L, null, NotificationChannel.EMAIL,
                "user@example.test", "SmartGN alert", "Follow the safety instructions.");

        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(header("Idempotency-Key", "smartgn-notification/42"))
                .andExpect(content().json("""
                        {"from":"alerts@example.test","to":["user@example.test"],
                         "subject":"SmartGN alert","text":"Follow the safety instructions."}
                        """))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(header("Idempotency-Key", "smartgn-notification/42"))
                .andRespond(withSuccess("{\"id\":\"provider-id\"}", MediaType.APPLICATION_JSON));

        assertEquals(NotificationDispatchResult.Outcome.TRANSIENT_FAILURE, adapter.send(message).outcome());
        assertEquals(NotificationDispatchResult.accepted("provider-id"), adapter.send(message));
        server.verify();
    }
}
