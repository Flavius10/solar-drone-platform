package com.solar.backend.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

public class QuoteDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Company {
        private String name;
        private String email;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateRequest {
        private Long panelId;
        private String description;
        private List<Company> companies;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ManualOffer {
        private String companyName;
        private String companyEmail;
        private Double amount;
        private String notes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Submit {
        private Double amount;
        private String notes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Offer {
        private Long id;
        private String companyName;
        private String companyEmail;
        private Double amount;
        private String notes;
        private String status;
        private String source;
        private Boolean emailSent;
        private LocalDateTime invitedAt;
        private LocalDateTime receivedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Request {
        private Long id;
        private Long farmId;
        private Long panelId;
        private Integer rowNumber;
        private Integer columnNumber;
        private String panelLabel;
        private String defectType;
        private Double confidence;
        private Double estimatedCost;
        private String currency;
        private String description;
        private String createdBy;
        private LocalDateTime createdAt;
        private List<Offer> offers;
        private Integer receivedCount;
        private Double medianAmount;
        private Double averageAmount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PublicInfo {
        private String companyName;
        private String farmName;
        private String location;
        private String panel;
        private Integer wattage;
        private String defectType;
        private Double confidence;
        private String description;
        private String currency;
        private String status;
        private Double amount;
        private String notes;
    }
}
