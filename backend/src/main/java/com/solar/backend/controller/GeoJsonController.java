package com.solar.backend.controller;

import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.service.FarmAccessService;
import com.solar.backend.service.ProductionLossService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

/**
 * Open defects of a farm as GeoJSON (needs panel georeferencing), for Google Earth, QGIS, drone apps or a technician's phone.
 */
@RestController
@RequestMapping("/api/farms/{farmId}/defects.geojson")
public class GeoJsonController {

    private final ProductionLossService productionLossService;
    private final FarmAccessService farmAccessService;

    public GeoJsonController(ProductionLossService productionLossService, FarmAccessService farmAccessService) {
        this.productionLossService = productionLossService;
        this.farmAccessService = farmAccessService;
    }

    @GetMapping
    public ResponseEntity<String> get(@PathVariable Long farmId) {
        farmAccessService.requireAccess(farmId);
        StringBuilder sb = new StringBuilder("{\"type\":\"FeatureCollection\",\"features\":[");
        boolean first = true;
        for (RepairPriorityDTO d : productionLossService.getPriorities(farmId)) {
            if (d.getPanelLatitude() == null || d.getPanelLongitude() == null) continue;
            if (!first) sb.append(',');
            first = false;
            sb.append(String.format(Locale.ROOT,
                    "{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[%.7f,%.7f]},"
                            + "\"properties\":{\"panelId\":%d,\"row\":%d,\"column\":%d,\"defect\":\"%s\",\"monthlyLoss\":%.2f,\"currency\":\"%s\"}}",
                    d.getPanelLongitude(), d.getPanelLatitude(), d.getPanelId(), d.getRowNumber(), d.getColumnNumber(),
                    d.getDefectType(), d.getMonthlyLossMoney() == null ? 0.0 : d.getMonthlyLossMoney(),
                    d.getCurrency() == null ? "" : d.getCurrency()));
        }
        sb.append("]}");
        return ResponseEntity.ok()
                .header("Content-Type", "application/geo+json")
                .header("Content-Disposition", "attachment; filename=defects.geojson")
                .body(sb.toString());
    }
}
