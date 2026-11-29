package com.ventrax.alerting.notifications.infrastructure.notifications;

import com.ventrax.alerting.notifications.application.outbound.NotificationDispatchResult;
import com.ventrax.alerting.notifications.application.outbound.NotificationMessage;
import com.ventrax.alerting.notifications.domain.model.valueobjects.NotificationChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LiveNotificationAdapterTest {
    private static final String INFOBIP_URL = "https://account.api.infobip.com/whatsapp/1/message/template";
    private static final String TWILIO_URL =
            "https://api.twilio.com/2010-04-01/Accounts/AC-test/Messages.json";

    private final NotificationProperties properties = new NotificationProperties("live", true, 1000, 10, 5,
            null, new NotificationProperties.Twilio("AC-test", "test", "+15550000000"),
            new NotificationProperties.Infobip("https://account.api.infobip.com/", "test-key", "+15550000000",
                    "smartgn_alert", "es"));
    private final ProviderHttpClientFactory factory = mock(ProviderHttpClientFactory.class);
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        when(factory.create()).thenReturn(builder.build());
    }

    @Test
    void infobipUsesApprovedTemplateAndRequiresProviderAcceptance() {
        server.expect(requestTo(INFOBIP_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "App test-key"))
                .andExpect(content().json("""
                        {"messages":[{"from":"15550000000","to":"15550000001",
                         "notifyUrl":"https://api.smartgn.example/api/v1/provider-receipts/infobip",
                         "callbackData":"smartgn-alerting",
                         "content":{"templateName":"smartgn_alert","language":"es","templateData":{
                          "body":{"placeholders":["SmartGN alert","Stay outside."]}}}}]}
                        """))
                .andRespond(withSuccess("""
                        {"messages":[{"messageId":"infobip-1","status":{"groupId":1}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(INFOBIP_URL))
                .andRespond(withSuccess("""
                        {"messages":[{"messageId":"infobip-2","status":{"groupId":5}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(INFOBIP_URL))
                .andRespond(withSuccess("{\"messages\":[]}", MediaType.APPLICATION_JSON));

        var adapter = new InfobipNotificationAdapter(properties, factory, "https://api.smartgn.example");
        var message = message(NotificationChannel.WHATSAPP);
        assertEquals(NotificationDispatchResult.accepted("infobip-1"), adapter.send(message));
        assertEquals(NotificationDispatchResult.Outcome.PERMANENT_FAILURE, adapter.send(message).outcome());
        assertEquals(NotificationDispatchResult.Outcome.INDETERMINATE, adapter.send(message).outcome());
        server.verify();
    }

    @Test
    void twilioUsesFormAndRequiresMessageSid() {
        server.expect(requestTo(TWILIO_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Basic QUMtdGVzdDp0ZXN0"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().formDataContains(java.util.Map.of(
                        "From", "+15550000000", "To", "+15550000001",
                        "Body", "SmartGN alert\n\nStay\noutside.",
                        "StatusCallback", "https://api.smartgn.example/api/v1/provider-receipts/twilio#rc=3&rp=5xx,ct,rt")))
                .andRespond(withSuccess("{\"sid\":\"SM-test\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(TWILIO_URL))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        var adapter = new TwilioNotificationAdapter(properties, factory, "https://api.smartgn.example");
        var message = message(NotificationChannel.SMS);
        assertEquals(NotificationDispatchResult.accepted("SM-test"), adapter.send(message));
        assertEquals(NotificationDispatchResult.Outcome.INDETERMINATE, adapter.send(message).outcome());
        server.verify();
    }

    private NotificationMessage message(NotificationChannel channel) {
        return new NotificationMessage(42L, 17L, null, channel,
                "+15550000001", "SmartGN alert", "Stay\noutside.");
    }
}
