package com.solar.backend.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "panels", uniqueConstraints = @UniqueConstraint(columnNames = {"farm_id", "panel_row", "panel_column"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Panel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "farm_id")
    private Farm farm;

    @Column(name = "panel_row", nullable = false)
    private Integer rowNumber;

    @Column(name = "panel_column", nullable = false)
    private Integer columnNumber;

    private String label;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    
    
    
    
    
    
    @Column(name = "wattage")
    private Integer wattage;

    @Enumerated(EnumType.STRING)
    @Column(name = "panel_tier")
    private PanelTier tier;

    @Column(name = "install_date")
    private java.time.LocalDate installDate;

    @Column(name = "warranty_years")
    private Integer warrantyYears;

    @Transient
    public java.time.LocalDate getWarrantyEndDate() {
        if (installDate == null || warrantyYears == null) return null;
        return installDate.plusYears(warrantyYears);
    }

    @Transient
    public boolean isUnderWarranty() {
        java.time.LocalDate end = getWarrantyEndDate();
        return end != null && !end.isBefore(java.time.LocalDate.now());
    }

    @Transient
    public int getEffectiveWattage() {
        if (wattage != null) return wattage;
        if (farm != null && farm.getDefaultWattage() != null) return farm.getDefaultWattage();
        return 400;
    }

    @Transient
    public PanelTier getEffectiveTier() {
        if (tier != null) return tier;
        if (farm != null && farm.getDefaultTier() != null) return farm.getDefaultTier();
        return PanelTier.STANDARD;
    }
}