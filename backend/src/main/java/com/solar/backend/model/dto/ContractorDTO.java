package com.solar.backend.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContractorDTO {
    private String name;
    private String category;
    private String phone;
    private String email;
    private String website;
    private String address;
    private Double distanceKm;
    private Double latitude;
    private Double longitude;
    private Boolean solarSpecialist;
    private Integer score;
    private String mapUrl;
}
