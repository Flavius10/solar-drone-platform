package com.solar.backend.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Table(name = "farms")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Farm {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String name;

    private String location;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    private LocalDateTime createdAt;

    // Georeferencing: GPS of panel (row 1, col 1), direction of the columns and spacing, used to give panels coordinates
    @Column(name = "geo_origin_lat")
    private Double geoOriginLat;
    @Column(name = "geo_origin_lon")
    private Double geoOriginLon;
    @Column(name = "geo_bearing_deg")
    private Double geoBearingDeg;
    @Column(name = "geo_row_spacing_m")
    private Double geoRowSpacingM;
    @Column(name = "geo_col_spacing_m")
    private Double geoColSpacingM;

    
    
    
    @Column(name = "default_wattage")
    private Integer defaultWattage = 400;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_tier")
    private PanelTier defaultTier = PanelTier.STANDARD;

    
    
    
    @Column(name = "critical_confidence_threshold")
    private Double criticalConfidenceThreshold = 0.7;

    
    
    
    
    @Column(name = "critical_defect_types")
    private String criticalDefectTypesCsv = "HOTSPOT,CRACK,PID_EFFECT,DIODE_FAILURE";

    @Transient
    public Set<String> getCriticalDefectTypes() {
        if (criticalDefectTypesCsv == null || criticalDefectTypesCsv.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(criticalDefectTypesCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toUpperCase)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public void setCriticalDefectTypes(Set<String> types) {
        this.criticalDefectTypesCsv = (types == null || types.isEmpty())
                ? "" : String.join(",", types);
    }

    
    
    @Column(name = "webhook_url")
    private String webhookUrl;

    
    
    
    @Enumerated(EnumType.STRING)
    @Column(name = "currency")
    private Currency currency = Currency.USD;

    
    
    
    
    @Column(name = "labor_rate_per_hour")
    private Double laborRatePerHour;

    
    
    
    @Column(name = "energy_price_per_kwh")
    private Double energyPricePerKwh;

    @Column(name = "peak_sun_hours")
    private Double peakSunHours = 3.5;

    @Column(name = "monthly_report_enabled")
    private Boolean monthlyReportEnabled = false;

    @Column(name = "report_recipients")
    private String reportRecipients;

    @Column(name = "whatsapp_phone")
    private String whatsappPhone;

    @Column(name = "whatsapp_api_key")
    private String whatsappApiKey;

    @Column(name = "report_company_name")
    private String reportCompanyName;

    @Column(name = "report_accent_color")
    private String reportAccentColor;

    
    
    @Column(name = "report_logo_path")
    private String reportLogoPath;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
