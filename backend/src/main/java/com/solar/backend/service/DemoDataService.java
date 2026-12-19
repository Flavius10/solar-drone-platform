package com.solar.backend.service;

import com.solar.backend.mapper.FarmMapper;
import com.solar.backend.model.Currency;
import com.solar.backend.model.DefectType;
import com.solar.backend.model.Farm;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.model.PanelTier;
import com.solar.backend.model.dto.FarmDTO;
import com.solar.backend.repository.FarmRepository;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Service
public class DemoDataService {

    private static final int ROWS = 6;
    private static final int COLUMNS = 8;

    private static final DefectType[] DEMO_DEFECTS = {
            DefectType.CRACK, DefectType.CRACK,
            DefectType.HOTSPOT,
            DefectType.SOILING_LIGHT, DefectType.SOILING_MODERATE, DefectType.SOILING_HEAVY,
            DefectType.BIRD_DROPPINGS,
            DefectType.DIODE_FAILURE,
            DefectType.PID_EFFECT
    };

    private final FarmRepository farmRepository;
    private final PanelRepository panelRepository;
    private final InspectionRepository inspectionRepository;
    private final RepairCostService repairCostService;
    private final AuditLogService auditLogService;

    public DemoDataService(FarmRepository farmRepository, PanelRepository panelRepository,
                           InspectionRepository inspectionRepository, RepairCostService repairCostService,
                           AuditLogService auditLogService) {
        this.farmRepository = farmRepository;
        this.panelRepository = panelRepository;
        this.inspectionRepository = inspectionRepository;
        this.repairCostService = repairCostService;
        this.auditLogService = auditLogService;
    }

    public FarmDTO seedDemoFarm() {
        Random random = new Random();
        String username = auditLogService.getCurrentUsername();

        Farm farm = new Farm();
        farm.setName(uniqueName());
        farm.setLocation("Cluj-Napoca");
        farm.setCurrency(Currency.EUR);
        farm.setDefaultWattage(450);
        farm.setDefaultTier(PanelTier.STANDARD);
        farm.setEnergyPricePerKwh(0.14);
        farm.setPeakSunHours(3.6);
        // georeferenced demo: flight planner, GeoJSON export and GPS matching work immediately
        farm.setGeoOriginLat(46.7712);
        farm.setGeoOriginLon(23.5897);
        farm.setGeoBearingDeg(0.0);
        farm.setGeoRowSpacingM(5.0);
        farm.setGeoColSpacingM(2.2);
        farm = farmRepository.save(farm);

        LocalDate today = LocalDate.now();
        int[] daysAgoOptions = {110, 62, 21, 4};

        for (int row = 1; row <= ROWS; row++) {
            for (int column = 1; column <= COLUMNS; column++) {
                Panel panel = new Panel();
                panel.setFarm(farm);
                panel.setRowNumber(row);
                panel.setColumnNumber(column);
                panel.setLabel(String.format("R%dC%d", row, column));
                com.solar.backend.util.GeoUtil.LatLon pos = com.solar.backend.util.GeoUtil.gridToLatLon(
                        46.7712, 23.5897, 0.0, 5.0, 2.2, row, column);
                panel.setLatitude(pos.lat);
                panel.setLongitude(pos.lon);
                panel.setInstallDate(today.minusYears(1 + random.nextInt(8)).minusDays(random.nextInt(300)));
                panel.setWarrantyYears(random.nextInt(4) == 0 ? 5 : 12);
                panel = panelRepository.save(panel);

                boolean stale = random.nextInt(8) == 0;
                boolean persistentDefect = random.nextInt(100) < 28;
                DefectType defect = DEMO_DEFECTS[random.nextInt(DEMO_DEFECTS.length)];
                int defectStartsAt = random.nextInt(3);

                List<Integer> dates = new ArrayList<>();
                int limit = stale ? 2 : daysAgoOptions.length;
                for (int i = 0; i < limit; i++) {
                    dates.add(daysAgoOptions[i]);
                }

                for (int i = 0; i < dates.size(); i++) {
                    boolean isDefect = persistentDefect && i >= defectStartsAt;
                    double confidence = isDefect ? 0.62 + random.nextDouble() * 0.36 : 0.86 + random.nextDouble() * 0.13;
                    DefectType type = isDefect ? defect : DefectType.NONE;
                    RepairCostService.CostEstimate estimate = repairCostService.estimateCost(type.name(), confidence, panel);

                    Inspection inspection = new Inspection();
                    inspection.setPanel(panel);
                    inspection.setInspectionDate(today.minusDays(dates.get(i)));
                    inspection.setInspectionType("RGB");
                    inspection.setStatus(isDefect ? "DEFECT" : "OK");
                    inspection.setDefectType(type.name());
                    inspection.setConfidenceScore(Math.round(confidence * 100.0) / 100.0);
                    inspection.setEstimatedRepairCost(estimate.amount());
                    inspection.setCostCurrency(estimate.currency().name());
                    inspection.setProcessingStatus("COMPLETE");
                    inspection.setUploadedBy(username);
                    inspectionRepository.save(inspection);
                }
            }
        }

        auditLogService.logCurrentUser("CREATE_DEMO_FARM",
                "Created demo farm '" + farm.getName() + "' with " + (ROWS * COLUMNS) + " panels");
        return FarmMapper.toDTO(farm);
    }

    private String uniqueName() {
        String base = "Demo Farm";
        if (farmRepository.findByName(base) == null) return base;
        int suffix = 2;
        while (farmRepository.findByName(base + " " + suffix) != null) {
            suffix++;
        }
        return base + " " + suffix;
    }
}
