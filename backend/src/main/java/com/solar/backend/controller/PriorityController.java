package com.solar.backend.controller;

import com.solar.backend.service.ProductionLossService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/priorities")
@CrossOrigin(origins = "http://localhost:4200")
public class PriorityController {

    private final ProductionLossService productionLossService;

    public PriorityController(ProductionLossService productionLossService) {
        this.productionLossService = productionLossService;
    }

    @GetMapping
    public ResponseEntity<?> getPriorities(@RequestParam(value = "farmId", required = false) Long farmId) {
        try {
            return ResponseEntity.ok(productionLossService.getPriorities(farmId));
        } catch (org.springframework.security.access.AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        }
    }
}
