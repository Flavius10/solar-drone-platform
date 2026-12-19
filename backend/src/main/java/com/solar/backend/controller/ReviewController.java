package com.solar.backend.controller;

import com.solar.backend.service.ReviewService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/inspections/review")
public class ReviewController {

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @GetMapping("/queue")
    public ResponseEntity<?> queue(@RequestParam(required = false) Long farmId,
                                   @RequestParam(required = false, defaultValue = "UNCERTAIN") String mode,
                                   @RequestParam(required = false, defaultValue = "30") int limit) {
        try {
            return ResponseEntity.ok(service.queue(farmId, mode, limit));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/stats")
    public ResponseEntity<?> stats(@RequestParam(required = false) Long farmId) {
        try {
            return ResponseEntity.ok(service.stats(farmId));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        }
    }
}
