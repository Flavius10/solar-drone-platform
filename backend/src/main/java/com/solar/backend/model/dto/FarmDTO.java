package com.solar.backend.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FarmDTO {
    private Long id;
    private String name;
    private String location;
    private Integer defaultWattage;
    private String defaultTier;
    private Double criticalConfidenceThreshold;
    private Set<String> criticalDefectTypes;
    private String webhookUrl;
    private String whatsappPhone;
    private String whatsappApiKey;
    private Boolean whatsappConfigured;
    private Boolean monthlyReportEnabled;
    private String reportRecipients;
    private String currency;
    private Double laborRatePerHour;
    private Double energyPricePerKwh;
    private Double peakSunHours;
    private String reportCompanyName;
    private String reportAccentColor;
    
    
    
    
    
    
    private Boolean hasReportLogo;
}
