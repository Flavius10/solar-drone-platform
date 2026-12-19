package com.solar.backend.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RepairPriorityDTO {
    private Long inspectionId;
    private Long panelId;
    private Long farmId;
    private Integer rowNumber;
    private Integer columnNumber;
    private Double panelLatitude;
    private Double panelLongitude;
    private String panelLabel;
    private String defectType;
    private Double confidence;
    private Integer wattage;
    private String currency;
    private Double repairCost;
    private Double monthlyLossKwh;
    private Double monthlyLossMoney;
    private Double paybackDays;
    private Double priorityScore;
    private Integer rank;
    private Boolean underWarranty;
    private String costSource;
    private Integer quoteCount;
    private java.time.LocalDate warrantyEndDate;
}
