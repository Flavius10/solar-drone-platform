package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.Panel;
import com.solar.backend.repository.FarmRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.util.GeoUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Gives panels real-world coordinates from a simple grid model (origin, bearing, spacing),
 * so that GPS from drone telemetry can be matched to the nearest panel.
 */
@Service
public class GeoreferenceService {

    public record Georeference(Double originLat, Double originLon, Double bearingDeg,
                               Double rowSpacingM, Double colSpacingM, Integer panelsWithCoordinates, Integer panelsTotal) {
    }

    private final FarmRepository farmRepository;
    private final PanelRepository panelRepository;
    private final FarmAccessService farmAccessService;
    private final AuditLogService auditLogService;

    public GeoreferenceService(FarmRepository farmRepository, PanelRepository panelRepository,
                               FarmAccessService farmAccessService, AuditLogService auditLogService) {
        this.farmRepository = farmRepository;
        this.panelRepository = panelRepository;
        this.farmAccessService = farmAccessService;
        this.auditLogService = auditLogService;
    }

    public Georeference get(Long farmId) {
        farmAccessService.requireAccess(farmId);
        Farm farm = load(farmId);
        return toDto(farm);
    }

    public Georeference save(Long farmId, Georeference in) {
        farmAccessService.requireAccess(farmId);
        Farm farm = load(farmId);
        if (in.originLat() != null && Math.abs(in.originLat()) > 90) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90.");
        }
        if (in.originLon() != null && Math.abs(in.originLon()) > 180) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180.");
        }
        if ((in.rowSpacingM() != null && in.rowSpacingM() <= 0) || (in.colSpacingM() != null && in.colSpacingM() <= 0)) {
            throw new IllegalArgumentException("Spacing must be greater than 0.");
        }
        farm.setGeoOriginLat(in.originLat());
        farm.setGeoOriginLon(in.originLon());
        farm.setGeoBearingDeg(in.bearingDeg());
        farm.setGeoRowSpacingM(in.rowSpacingM());
        farm.setGeoColSpacingM(in.colSpacingM());
        farmRepository.save(farm);
        auditLogService.logCurrentUser("UPDATE_GEOREFERENCE", "Farm '" + farm.getName() + "'");
        return toDto(farm);
    }

    @Transactional
    public Georeference apply(Long farmId) {
        farmAccessService.requireAccess(farmId);
        Farm farm = load(farmId);
        if (farm.getGeoOriginLat() == null || farm.getGeoOriginLon() == null
                || farm.getGeoRowSpacingM() == null || farm.getGeoColSpacingM() == null) {
            throw new IllegalArgumentException("Set origin, row spacing and column spacing first.");
        }
        double bearing = farm.getGeoBearingDeg() == null ? 0.0 : farm.getGeoBearingDeg();
        List<Panel> panels = panelRepository.findByFarmId(farmId);
        for (Panel p : panels) {
            GeoUtil.LatLon pos = GeoUtil.gridToLatLon(farm.getGeoOriginLat(), farm.getGeoOriginLon(), bearing,
                    farm.getGeoRowSpacingM(), farm.getGeoColSpacingM(), p.getRowNumber(), p.getColumnNumber());
            p.setLatitude(pos.lat);
            p.setLongitude(pos.lon);
        }
        panelRepository.saveAll(panels);
        auditLogService.logCurrentUser("APPLY_GEOREFERENCE",
                "Farm '" + farm.getName() + "', " + panels.size() + " panouri cu coordonate");
        return toDto(farm);
    }

    private Farm load(Long farmId) {
        return farmRepository.findById(farmId)
                .orElseThrow(() -> new IllegalArgumentException("Farm not found with id " + farmId));
    }

    private Georeference toDto(Farm farm) {
        List<Panel> panels = panelRepository.findByFarmId(farm.getId());
        int with = (int) panels.stream().filter(p -> p.getLatitude() != null && p.getLongitude() != null).count();
        return new Georeference(farm.getGeoOriginLat(), farm.getGeoOriginLon(), farm.getGeoBearingDeg(),
                farm.getGeoRowSpacingM(), farm.getGeoColSpacingM(), with, panels.size());
    }
}
