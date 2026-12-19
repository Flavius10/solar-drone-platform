package com.solar.backend.service;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Service
public class WebhookService {

    private final RestTemplate restTemplate;

    private final RestTemplate externalRestTemplate;

    public WebhookService(RestTemplate restTemplate, @Qualifier("externalRestTemplate") RestTemplate externalRestTemplate) {
        this.restTemplate = restTemplate;
        this.externalRestTemplate = externalRestTemplate;
    }

    public void sendWhatsapp(String phone, String apiKey, String text) {
        if (phone == null || phone.isBlank() || apiKey == null || apiKey.isBlank()) return;
        java.net.URI uri = UriComponentsBuilder.fromUriString("https://api.callmebot.com/whatsapp.php")
                .queryParam("phone", phone)
                .queryParam("text", text)
                .queryParam("apikey", apiKey)
                .build()
                .encode()
                .toUri();
        externalRestTemplate.getForEntity(uri, String.class);
    }

    
    
    
    public void send(String webhookUrl, String text) {
        if (webhookUrl == null || webhookUrl.isBlank()) return;

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, String>> request = new HttpEntity<>(Map.of("text", text), headers);
        restTemplate.postForEntity(webhookUrl, request, String.class);
    }
}
