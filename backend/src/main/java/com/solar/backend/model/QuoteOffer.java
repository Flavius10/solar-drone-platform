package com.solar.backend.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "quote_offers")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class QuoteOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "request_id", nullable = false)
    private QuoteRequest request;

    private String companyName;

    private String companyEmail;

    @Column(unique = true, nullable = false)
    private String token;

    private Double amount;

    @Column(columnDefinition = "TEXT")
    private String notes;

    private String status;

    private String source;

    private Boolean emailSent;

    private LocalDateTime invitedAt;

    private LocalDateTime receivedAt;

    @PrePersist
    protected void onCreate() {
        this.invitedAt = LocalDateTime.now();
        if (this.status == null) {
            this.status = "INVITED";
        }
    }
}
