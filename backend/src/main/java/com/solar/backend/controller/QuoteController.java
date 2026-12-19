package com.solar.backend.controller;

import com.solar.backend.model.dto.QuoteDTOs;
import com.solar.backend.service.QuoteService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@RestController
public class QuoteController {

    private final QuoteService quoteService;
    private final ConcurrentHashMap<String, long[]> hits = new ConcurrentHashMap<>();

    private void throttle(HttpServletRequest request) {
        long now = System.currentTimeMillis();
        long[] slot = hits.compute(request.getRemoteAddr(), (k, v) ->
                (v == null || now - v[0] > 60_000) ? new long[]{now, 1} : new long[]{v[0], v[1] + 1});
        if (slot[1] > 30) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Try again in a minute.");
        }
        if (hits.size() > 5000) {
            hits.entrySet().removeIf(e -> now - e.getValue()[0] > 60_000);
        }
    }

    public QuoteController(QuoteService quoteService) {
        this.quoteService = quoteService;
    }

    @PostMapping("/api/quotes")
    public QuoteDTOs.Request create(@RequestBody QuoteDTOs.CreateRequest body) {
        return quoteService.create(body);
    }

    @GetMapping("/api/quotes")
    public List<QuoteDTOs.Request> list(@RequestParam(required = false) Long farmId) {
        return quoteService.list(farmId);
    }

    @PostMapping("/api/quotes/{id}/offers")
    public QuoteDTOs.Request addOffer(@PathVariable Long id, @RequestBody QuoteDTOs.ManualOffer body) {
        return quoteService.addManualOffer(id, body);
    }

    @DeleteMapping("/api/quotes/offers/{offerId}")
    public ResponseEntity<Void> deleteOffer(@PathVariable Long offerId) {
        quoteService.deleteOffer(offerId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/public/quotes/{token}")
    public QuoteDTOs.PublicInfo publicInfo(@PathVariable String token, HttpServletRequest request) {
        throttle(request);
        return quoteService.getPublic(token);
    }

    @PostMapping("/api/public/quotes/{token}")
    public ResponseEntity<Void> publicSubmit(@PathVariable String token, @RequestBody QuoteDTOs.Submit body, HttpServletRequest request) {
        throttle(request);
        quoteService.submitPublic(token, body);
        return ResponseEntity.noContent().build();
    }
}
