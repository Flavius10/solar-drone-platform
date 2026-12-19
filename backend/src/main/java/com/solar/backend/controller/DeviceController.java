package com.solar.backend.controller;

import com.solar.backend.model.DeviceToken;
import com.solar.backend.repository.DeviceTokenRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/** Registers the phone's push token for the logged-in user. */
@RestController
@RequestMapping("/api/devices")
public class DeviceController {

    public record RegisterRequest(String token, String platform) {
    }

    private final DeviceTokenRepository repository;

    public DeviceController(DeviceTokenRepository repository) {
        this.repository = repository;
    }

    @PostMapping
    @Transactional
    public ResponseEntity<?> register(@RequestBody RegisterRequest request, Authentication auth) {
        if (request.token() == null || request.token().isBlank() || request.token().length() > 512) {
            return ResponseEntity.badRequest().body("Error: invalid token.");
        }
        DeviceToken device = repository.findByToken(request.token());
        if (device == null) {
            device = new DeviceToken();
            device.setToken(request.token());
            device.setCreatedAt(LocalDateTime.now());
        }
        // a phone belongs to whoever logged in last
        device.setUsername(auth.getName());
        device.setPlatform(request.platform() == null ? null : request.platform().toUpperCase());
        repository.save(device);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping
    @Transactional
    public ResponseEntity<?> unregister(@RequestParam("token") String token, Authentication auth) {
        DeviceToken device = repository.findByToken(token);
        if (device != null && device.getUsername().equals(auth.getName())) {
            repository.delete(device);
        }
        return ResponseEntity.noContent().build();
    }
}
