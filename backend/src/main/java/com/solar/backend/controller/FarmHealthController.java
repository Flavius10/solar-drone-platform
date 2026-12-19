package com.solar.backend.controller;

import com.solar.backend.service.FarmHealthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/farms/{farmId}/health")
public class FarmHealthController {

    private final FarmHealthService service;

    public FarmHealthController(FarmHealthService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> get(@PathVariable Long farmId) {
        try {
            return ResponseEntity.ok(service.getHealth(farmId));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        }
    }
}
