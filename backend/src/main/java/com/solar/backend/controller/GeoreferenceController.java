package com.solar.backend.controller;

import com.solar.backend.service.GeoreferenceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/farms/{farmId}/georeference")
public class GeoreferenceController {

    private final GeoreferenceService service;

    public GeoreferenceController(GeoreferenceService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> get(@PathVariable Long farmId) {
        try {
            return ResponseEntity.ok(service.get(farmId));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Error: " + e.getMessage());
        }
    }

    @PutMapping
    public ResponseEntity<?> save(@PathVariable Long farmId, @RequestBody GeoreferenceService.Georeference body) {
        try {
            return ResponseEntity.ok(service.save(farmId, body));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Error: " + e.getMessage());
        }
    }

    @PostMapping("/apply")
    public ResponseEntity<?> apply(@PathVariable Long farmId) {
        try {
            return ResponseEntity.ok(service.apply(farmId));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Error: " + e.getMessage());
        }
    }
}
