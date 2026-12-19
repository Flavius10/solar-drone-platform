package com.solar.backend.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "inspections")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Inspection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "panel_id")
    private Panel panel;

    private LocalDate inspectionDate;
    private String filePath;
    private String status;
    private String defectType;
    private Double confidenceScore;
    private Double estimatedRepairCost;

    
    
    
    
    private String costCurrency;

    private String inspectionType;

    
    
    private String processingStatus;

    
    @ManyToOne
    @JoinColumn(name = "video_batch_id")
    private VideoInspectionBatch videoBatch;

    private Integer frameIndex;
    private Double frameTimestampSeconds;

    // GPS position of the drone when the defect was seen (from the .SRT sidecar), if available
    private Double gpsLatitude;
    private Double gpsLongitude;
    // distance in meters between that GPS point and the assigned panel; null when assigned without GPS
    private Double gpsMatchDistanceM;

    
    
    
    
    private String uploadedBy;

    private String feedbackStatus;
    private String correctedDefectType;
    private String feedbackBy;
    private java.time.LocalDateTime feedbackAt;

    @Column(name = "detection_boxes", columnDefinition = "TEXT")
    private String detectionBoxes;
}