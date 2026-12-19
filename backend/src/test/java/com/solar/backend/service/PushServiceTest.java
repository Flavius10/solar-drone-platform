package com.solar.backend.service;

import com.solar.backend.repository.DeviceTokenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PushServiceTest {

    @Test
    void doesNothingWithoutFirebaseConfiguration() {
        DeviceTokenRepository repo = mock(DeviceTokenRepository.class);
        RestTemplate http = mock(RestTemplate.class);
        PushService service = new PushService(repo, http);
        ReflectionTestUtils.setField(service, "serviceAccountFile", "");

        assertFalse(service.isConfigured());
        service.sendToUsers(List.of("ana"), "t", "b", "/x");
        verifyNoInteractions(repo, http);
    }

    @Test
    void missingFileMeansNotConfigured() {
        PushService service = new PushService(mock(DeviceTokenRepository.class), mock(RestTemplate.class));
        ReflectionTestUtils.setField(service, "serviceAccountFile", "/no/such/file.json");
        assertFalse(service.isConfigured());
    }

    @Test
    void emptyRecipientsAreIgnored() {
        DeviceTokenRepository repo = mock(DeviceTokenRepository.class);
        PushService service = new PushService(repo, mock(RestTemplate.class));
        service.sendToUsers(List.of(), "t", "b", null);
        service.sendToUsers(null, "t", "b", null);
        verifyNoInteractions(repo);
    }
}
