package com.solar.backend.service;

import com.solar.backend.model.DeviceToken;
import com.solar.backend.repository.DeviceTokenRepository;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sends push notifications to the phones through Firebase Cloud Messaging (HTTP v1).
 * Does nothing unless fcm.service-account-file points to a Firebase service-account JSON.
 */
@Service
public class PushService {

    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    private final DeviceTokenRepository tokens;
    private final RestTemplate http;

    @Value("${fcm.service-account-file:}")
    private String serviceAccountFile;

    private String cachedAccessToken;
    private Instant cachedUntil = Instant.EPOCH;
    private Map<String, Object> account;

    public PushService(DeviceTokenRepository tokens, @Qualifier("externalRestTemplate") RestTemplate http) {
        this.tokens = tokens;
        this.http = http;
    }

    public boolean isConfigured() {
        return serviceAccountFile != null && !serviceAccountFile.isBlank() && Files.isReadable(Paths.get(serviceAccountFile));
    }

    /** Best-effort: never throws, a failed push must not break the main flow. */
    public void sendToUsers(Collection<String> usernames, String title, String body, String route) {
        if (usernames == null || usernames.isEmpty() || !isConfigured()) return;
        try {
            List<DeviceToken> devices = tokens.findByUsernameIn(usernames);
            if (devices.isEmpty()) return;
            String accessToken = accessToken();
            String projectId = String.valueOf(account.get("project_id"));
            String url = "https://fcm.googleapis.com/v1/projects/" + projectId + "/messages:send";
            for (DeviceToken d : devices) {
                try {
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_JSON);
                    headers.setBearerAuth(accessToken);
                    Map<String, Object> message = new HashMap<>();
                    message.put("token", d.getToken());
                    message.put("notification", Map.of("title", title, "body", body));
                    message.put("data", Map.of("route", route == null ? "/dashboard" : route));
                    http.postForEntity(url, new HttpEntity<>(Map.of("message", message), headers), String.class);
                } catch (org.springframework.web.client.HttpClientErrorException e) {
                    // 404 / 400 UNREGISTERED: the app was uninstalled, forget the token
                    if (e.getStatusCode().value() == 404 || e.getStatusCode().value() == 400) {
                        tokens.deleteByToken(d.getToken());
                    }
                } catch (Exception e) {
                    System.err.println("Push failed for one device: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            System.err.println("Push failed: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private synchronized String accessToken() throws Exception {
        if (cachedAccessToken != null && Instant.now().isBefore(cachedUntil)) return cachedAccessToken;
        if (account == null) {
            String json = Files.readString(Paths.get(serviceAccountFile), StandardCharsets.UTF_8);
            account = JsonMapper.builder().build().readValue(json, Map.class);
        }
        String pem = String.valueOf(account.get("private_key"))
                .replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
        PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
        Date now = new Date();
        String assertion = Jwts.builder()
                .issuer(String.valueOf(account.get("client_email")))
                .claim("scope", SCOPE)
                .audience().add("https://oauth2.googleapis.com/token").and()
                .issuedAt(now)
                .expiration(new Date(now.getTime() + 3_600_000))
                .signWith(key, Jwts.SIG.RS256)
                .compact();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");
        form.add("assertion", assertion);
        Map<String, Object> response = http.postForObject("https://oauth2.googleapis.com/token",
                new HttpEntity<>(form, headers), Map.class);
        cachedAccessToken = String.valueOf(response.get("access_token"));
        cachedUntil = Instant.now().plusSeconds(50 * 60);
        return cachedAccessToken;
    }
}
