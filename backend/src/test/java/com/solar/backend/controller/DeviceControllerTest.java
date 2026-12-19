package com.solar.backend.controller;

import com.solar.backend.model.DeviceToken;
import com.solar.backend.repository.DeviceTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DeviceControllerTest {

    private DeviceTokenRepository repo;
    private DeviceController controller;
    private final Authentication ana = new UsernamePasswordAuthenticationToken("ana", "x", List.of());

    @BeforeEach
    void setUp() {
        repo = mock(DeviceTokenRepository.class);
        controller = new DeviceController(repo);
    }

    @Test
    void registersNewDeviceForCurrentUser() {
        ResponseEntity<?> r = controller.register(new DeviceController.RegisterRequest("tok", "android"), ana);
        assertEquals(200, r.getStatusCode().value());
        ArgumentCaptor<DeviceToken> saved = ArgumentCaptor.forClass(DeviceToken.class);
        verify(repo).save(saved.capture());
        assertEquals("ana", saved.getValue().getUsername());
        assertEquals("ANDROID", saved.getValue().getPlatform());
        assertNotNull(saved.getValue().getCreatedAt());
    }

    @Test
    void reassignsAnExistingTokenToTheNewUser() {
        DeviceToken existing = new DeviceToken();
        existing.setToken("tok");
        existing.setUsername("bob");
        when(repo.findByToken("tok")).thenReturn(existing);
        controller.register(new DeviceController.RegisterRequest("tok", "ios"), ana);
        assertEquals("ana", existing.getUsername());
    }

    @Test
    void rejectsBlankOrHugeTokens() {
        assertEquals(400, controller.register(new DeviceController.RegisterRequest(" ", "ios"), ana).getStatusCode().value());
        assertEquals(400, controller.register(new DeviceController.RegisterRequest("x".repeat(600), "ios"), ana).getStatusCode().value());
        verify(repo, never()).save(any());
    }

    @Test
    void onlyTheOwnerCanUnregister() {
        DeviceToken d = new DeviceToken();
        d.setToken("tok");
        d.setUsername("bob");
        when(repo.findByToken("tok")).thenReturn(d);
        controller.unregister("tok", ana);
        verify(repo, never()).delete(any(DeviceToken.class));

        d.setUsername("ana");
        controller.unregister("tok", ana);
        verify(repo).delete(d);
    }
}
