package com.solar.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.client.RestTemplate;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class WebhookServiceTest {

    private RestTemplate rest;
    private RestTemplate external;
    private WebhookService service;

    @BeforeEach
    void setUp() {
        rest = mock(RestTemplate.class);
        external = mock(RestTemplate.class);
        service = new WebhookService(rest, external);
    }

    @Test
    void blankWebhookDoesNothing() {
        service.send("", "hi");
        service.send(null, "hi");
        verifyNoInteractions(rest);
    }

    @Test
    void webhookPostsToUrl() {
        service.send("https://hooks.example.com/x", "alert");
        verify(rest).postForEntity(eq("https://hooks.example.com/x"), any(), eq(String.class));
    }

    @Test
    void whatsappNeedsPhoneAndKey() {
        service.sendWhatsapp("", "key", "t");
        service.sendWhatsapp("+40700000000", null, "t");
        verifyNoInteractions(external);
    }

    @Test
    void whatsappBuildsEncodedCallMeBotUrl() {
        service.sendWhatsapp("+40712345678", "abc123", "Defect critic & urgent");
        ArgumentCaptor<URI> uri = ArgumentCaptor.forClass(URI.class);
        verify(external).getForEntity(uri.capture(), eq(String.class));
        String u = uri.getValue().toString();
        assertTrue(u.startsWith("https://api.callmebot.com/whatsapp.php?"));
        assertTrue(u.contains("apikey=abc123"));
        assertTrue(u.contains("Defect%20critic"));
    }
}
