package com.solar.backend.controller;

import com.solar.backend.model.Technician;
import com.solar.backend.repository.TechnicianRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/technicians")
public class TechnicianController {

    private final TechnicianRepository repository;

    public TechnicianController(TechnicianRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<Technician> list() {
        return repository.findAllByOrderByNameAsc();
    }

    @PostMapping
    public Technician create(@RequestBody Technician body) {
        validate(body);
        body.setId(null);
        return repository.save(body);
    }

    @PutMapping("/{id}")
    public Technician update(@PathVariable Long id, @RequestBody Technician body) {
        Technician existing = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Technician not found"));
        validate(body);
        existing.setName(body.getName().trim());
        existing.setCompany(body.getCompany());
        existing.setEmail(body.getEmail());
        existing.setPhone(body.getPhone());
        existing.setArea(body.getArea());
        existing.setSpecialties(body.getSpecialties());
        existing.setRating(body.getRating());
        existing.setNotes(body.getNotes());
        existing.setActive(body.getActive() == null ? Boolean.TRUE : body.getActive());
        return repository.save(existing);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!repository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Technician not found");
        }
        repository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private void validate(Technician t) {
        if (t.getName() == null || t.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
        }
        if (t.getRating() != null && (t.getRating() < 1 || t.getRating() > 5)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rating must be between 1 and 5");
        }
    }
}
