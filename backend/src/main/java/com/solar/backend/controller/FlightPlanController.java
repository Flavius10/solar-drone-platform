package com.solar.backend.controller;

import com.solar.backend.service.FlightPlanService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/farms/{farmId}/flight-plan")
public class FlightPlanController {

    private final FlightPlanService service;

    public FlightPlanController(FlightPlanService service) {
        this.service = service;
    }

    private FlightPlanService.Request request(Double altitude, Double sideOverlap, Double frontOverlap,
                                              Double fov, Double speed, String focus) {
        return new FlightPlanService.Request(altitude, sideOverlap, frontOverlap, fov, speed, focus);
    }

    @GetMapping
    public ResponseEntity<?> plan(@PathVariable Long farmId,
                                  @RequestParam(required = false) Double altitude,
                                  @RequestParam(required = false) Double sideOverlap,
                                  @RequestParam(required = false) Double frontOverlap,
                                  @RequestParam(required = false) Double fov,
                                  @RequestParam(required = false) Double speed,
                                  @RequestParam(required = false) String focus) {
        try {
            return ResponseEntity.ok(service.plan(farmId, request(altitude, sideOverlap, frontOverlap, fov, speed, focus)));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/export")
    public ResponseEntity<?> export(@PathVariable Long farmId,
                                    @RequestParam String format,
                                    @RequestParam(required = false) Double altitude,
                                    @RequestParam(required = false) Double sideOverlap,
                                    @RequestParam(required = false) Double frontOverlap,
                                    @RequestParam(required = false) Double fov,
                                    @RequestParam(required = false) Double speed,
                                    @RequestParam(required = false) String focus) {
        try {
            String body = service.export(farmId, request(altitude, sideOverlap, frontOverlap, fov, speed, focus), format);
            String f = format.toLowerCase();
            String type = f.equals("kml") ? "application/vnd.google-earth.kml+xml"
                    : f.equals("geojson") ? "application/geo+json" : "text/csv";
            String ext = f.equals("litchi") ? "csv" : f;
            return ResponseEntity.ok()
                    .header("Content-Type", type + "; charset=UTF-8")
                    .header("Content-Disposition", "attachment; filename=axela-flight-plan." + ext)
                    .body(body);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Error: " + e.getMessage());
        }
    }
}
