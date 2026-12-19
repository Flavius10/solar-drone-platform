package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.Panel;
import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.repository.FarmRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.util.FlightPlanExporter;
import com.solar.backend.util.FlightPlanner;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Survey flights over a georeferenced farm. Can restrict the lanes to the rows that need attention
 * (defects, or not inspected recently) so a battery is not wasted on healthy, freshly checked rows.
 */
@Service
public class FlightPlanService {

    public record Request(Double altitude, Double sideOverlap, Double frontOverlap, Double fov, Double speed, String focus) {
    }

    public record Point(double lat, double lon, double altitude, double heading, int lane) {
    }

    public record PanelDot(double lat, double lon, int row, int column, String state) {
    }

    public record FlightPlanDTO(List<Point> waypoints, List<PanelDot> panels, int lanes, double distanceM,
                                double durationMin, int photos, double footprintM, double photoIntervalM,
                                int batteriesNeeded, String focus, List<Integer> focusRows,
                                double altitude, double speed) {
    }

    private static final double USABLE_FLIGHT_MIN = 18.0;   // a typical battery, with a safety reserve

    private final FarmRepository farmRepository;
    private final PanelRepository panelRepository;
    private final FarmAccessService farmAccessService;
    private final FarmHealthService farmHealthService;
    private final ProductionLossService productionLossService;

    public FlightPlanService(FarmRepository farmRepository, PanelRepository panelRepository,
                             FarmAccessService farmAccessService, FarmHealthService farmHealthService,
                             ProductionLossService productionLossService) {
        this.farmRepository = farmRepository;
        this.panelRepository = panelRepository;
        this.farmAccessService = farmAccessService;
        this.farmHealthService = farmHealthService;
        this.productionLossService = productionLossService;
    }

    public FlightPlanDTO plan(Long farmId, Request req) {
        FlightContext c = build(farmId, req);
        FlightPlanner.Plan p = c.plan;
        List<Point> pts = new ArrayList<>();
        for (FlightPlanner.Waypoint w : p.waypoints) pts.add(new Point(w.lat, w.lon, w.altM, w.headingDeg, w.lane));
        int batteries = (int) Math.max(1, Math.ceil(p.durationMin / USABLE_FLIGHT_MIN));
        return new FlightPlanDTO(pts, c.dots, p.lanes, p.distanceM, p.durationMin, p.photos,
                Math.round(p.footprintM * 10.0) / 10.0, Math.round(p.photoIntervalM * 10.0) / 10.0, batteries,
                c.focus, c.focusRows, c.params.altitudeM, c.params.speedMs);
    }

    public String export(Long farmId, Request req, String format) {
        FlightContext c = build(farmId, req);
        String name = "Axela - " + c.farmName;
        return switch (format == null ? "" : format.toLowerCase()) {
            case "kml" -> FlightPlanExporter.toKml(name, c.plan);
            case "geojson" -> FlightPlanExporter.toGeoJson(c.plan);
            case "litchi" -> FlightPlanExporter.toLitchiCsv(c.plan, c.params.speedMs);
            default -> throw new IllegalArgumentException("Format must be kml, geojson or litchi.");
        };
    }

    private static final class FlightContext {
        FlightPlanner.Plan plan;
        FlightPlanner.Params params;
        List<PanelDot> dots = new ArrayList<>();
        List<Integer> focusRows;
        String focus;
        String farmName;
    }

    private FlightContext build(Long farmId, Request req) {
        farmAccessService.requireAccess(farmId);
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new IllegalArgumentException("Farm not found with id " + farmId));
        if (farm.getGeoOriginLat() == null || farm.getGeoOriginLon() == null
                || farm.getGeoRowSpacingM() == null || farm.getGeoColSpacingM() == null) {
            throw new IllegalArgumentException("Set the farm georeference first (Farm Management).");
        }
        List<Panel> panels = panelRepository.findByFarmId(farmId);
        if (panels.isEmpty()) throw new IllegalArgumentException("The farm has no panels.");

        FlightPlanner.Params p = new FlightPlanner.Params();
        if (req.altitude() != null) p.altitudeM = req.altitude();
        if (req.sideOverlap() != null) p.sideOverlap = req.sideOverlap();
        if (req.frontOverlap() != null) p.frontOverlap = req.frontOverlap();
        if (req.fov() != null) p.fovDeg = req.fov();
        if (req.speed() != null) p.speedMs = req.speed();

        int rows = 0, cols = 0;
        for (Panel x : panels) {
            rows = Math.max(rows, x.getRowNumber());
            cols = Math.max(cols, x.getColumnNumber());
        }

        Map<Long, LocalDate> last = farmHealthService.lastInspectionDates(farmId);
        LocalDate cutoff = LocalDate.now().minusDays(FarmHealthService.STALE_DAYS);
        Set<Long> defective = new HashSet<>();
        for (RepairPriorityDTO d : productionLossService.getPriorities(farmId)) defective.add(d.getPanelId());

        String focus = req.focus() == null ? "ALL" : req.focus().toUpperCase();
        Set<Integer> focusRows = new HashSet<>();
        FlightContext c = new FlightContext();
        for (Panel x : panels) {
            LocalDate d = last.get(x.getId());
            boolean stale = d == null || d.isBefore(cutoff);
            boolean bad = defective.contains(x.getId());
            if (("DEFECTS".equals(focus) && bad) || ("STALE".equals(focus) && stale) || ("ATTENTION".equals(focus) && (bad || stale))) {
                focusRows.add(x.getRowNumber());
            }
            if (x.getLatitude() != null && x.getLongitude() != null) {
                c.dots.add(new PanelDot(x.getLatitude(), x.getLongitude(), x.getRowNumber(), x.getColumnNumber(),
                        bad ? "DEFECT" : stale ? "STALE" : "OK"));
            }
        }
        List<Integer> rowList = null;
        if (!"ALL".equals(focus)) {
            if (!Set.of("DEFECTS", "STALE", "ATTENTION").contains(focus)) {
                throw new IllegalArgumentException("Focus must be ALL, DEFECTS, STALE or ATTENTION.");
            }
            if (focusRows.isEmpty()) throw new IllegalArgumentException("Nothing to inspect for this focus - all rows are fine.");
            rowList = new ArrayList<>(focusRows);
            rowList.sort(Integer::compare);
        }

        c.params = p;
        c.focus = focus;
        c.focusRows = rowList;
        c.farmName = farm.getName();
        c.plan = FlightPlanner.plan(farm.getGeoOriginLat(), farm.getGeoOriginLon(),
                farm.getGeoBearingDeg() == null ? 0.0 : farm.getGeoBearingDeg(),
                farm.getGeoRowSpacingM(), farm.getGeoColSpacingM(), rows, cols, rowList, p);
        return c;
    }
}
