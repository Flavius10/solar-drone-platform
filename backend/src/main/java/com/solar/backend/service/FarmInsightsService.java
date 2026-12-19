package com.solar.backend.service;

import com.solar.backend.model.Panel;
import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.model.dto.WeatherOutlookDTO;
import com.solar.backend.repository.PanelRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class FarmInsightsService {

    private static final int REPAIRS_PER_DAY = 4;
    private static final int MIN_ROW_DEFECTS = 2;
    private static final double MIN_ROW_SHARE = 0.3;
    private static final Set<String> SOILING_TYPES = Set.of("SOILING_LIGHT", "SOILING_MODERATE", "SOILING_HEAVY", "BIRD_DROPPINGS");

    private final ProductionLossService productionLossService;
    private final WeatherService weatherService;
    private final PanelRepository panelRepository;
    private final FarmAccessService farmAccessService;

    public FarmInsightsService(ProductionLossService productionLossService, WeatherService weatherService,
                               PanelRepository panelRepository, FarmAccessService farmAccessService) {
        this.productionLossService = productionLossService;
        this.weatherService = weatherService;
        this.panelRepository = panelRepository;
        this.farmAccessService = farmAccessService;
    }

    public record RowAlert(int rowNumber, int defectiveCount, int totalPanels, double sharePercent,
                           String dominantDefect, String probableCause, double monthlyLoss, String currency,
                           boolean contiguous, List<Long> panelIds) {
    }

    public record PlanTask(String type, Long panelId, Integer rowNumber, Integer columnNumber, String defectType,
                           double monthlyLoss, String currency) {
    }

    public record PlanDay(LocalDate date, String condition, Double rainMm, Double temperatureMax,
                          boolean repairOk, boolean cleaningOk, List<PlanTask> tasks) {
    }

    public record MaintenancePlan(boolean weatherAvailable, LocalDate bestCleaningDate, List<PlanDay> days,
                                  int unscheduledRepairs, String locationName) {
    }

    public List<RowAlert> getRowAlerts(Long farmId) {
        farmAccessService.requireAccess(farmId);
        List<RepairPriorityDTO> priorities = productionLossService.getPriorities(farmId);
        Map<Integer, Integer> totals = new LinkedHashMap<>();
        for (Panel p : panelRepository.findByFarmId(farmId)) {
            totals.merge(p.getRowNumber(), 1, Integer::sum);
        }
        Map<Integer, List<RepairPriorityDTO>> byRow = new LinkedHashMap<>();
        for (RepairPriorityDTO d : priorities) {
            byRow.computeIfAbsent(d.getRowNumber(), k -> new ArrayList<>()).add(d);
        }

        List<RowAlert> alerts = new ArrayList<>();
        for (Map.Entry<Integer, List<RepairPriorityDTO>> e : byRow.entrySet()) {
            List<RepairPriorityDTO> list = e.getValue();
            int total = Math.max(totals.getOrDefault(e.getKey(), list.size()), list.size());
            double share = (double) list.size() / total;
            if (list.size() < MIN_ROW_DEFECTS || share < MIN_ROW_SHARE) continue;

            Map<String, Integer> counts = new LinkedHashMap<>();
            double loss = 0;
            for (RepairPriorityDTO d : list) {
                counts.merge(d.getDefectType(), 1, Integer::sum);
                loss += d.getMonthlyLossMoney();
            }
            String dominant = counts.entrySet().stream().max(Map.Entry.comparingByValue()).get().getKey();

            List<Integer> cols = list.stream().map(RepairPriorityDTO::getColumnNumber).sorted().toList();
            boolean contiguous = true;
            for (int i = 1; i < cols.size(); i++) {
                if (cols.get(i) - cols.get(i - 1) > 1) {
                    contiguous = false;
                    break;
                }
            }

            alerts.add(new RowAlert(e.getKey(), list.size(), total, Math.round(share * 1000.0) / 10.0, dominant,
                    probableCause(dominant, counts.size(), contiguous), Math.round(loss * 100.0) / 100.0,
                    list.get(0).getCurrency(), contiguous, list.stream().map(RepairPriorityDTO::getPanelId).toList()));
        }
        alerts.sort(Comparator.comparingDouble(RowAlert::monthlyLoss).reversed());
        return alerts;
    }

    private String probableCause(String dominant, int distinctTypes, boolean contiguous) {
        if (distinctTypes > 2) return "MIXED";
        return switch (dominant) {
            case "PID_EFFECT" -> "PID";
            case "HOTSPOT", "DIODE_FAILURE" -> contiguous ? "WIRING" : "CONNECTORS";
            case "OBSTRUCTION" -> "SHADING";
            case "CRACK" -> "MECHANICAL";
            case "SOILING_LIGHT", "SOILING_MODERATE", "SOILING_HEAVY", "BIRD_DROPPINGS" -> "SOILING";
            default -> "MIXED";
        };
    }

    public MaintenancePlan getMaintenancePlan(Long farmId) {
        farmAccessService.requireAccess(farmId);
        List<RepairPriorityDTO> priorities = productionLossService.getPriorities(farmId);

        WeatherOutlookDTO outlook = null;
        try {
            outlook = weatherService.getOutlook(farmId);
        } catch (Exception ignored) {
        }

        List<PlanDay> days = new ArrayList<>();
        List<List<PlanTask>> tasksPerDay = new ArrayList<>();
        if (outlook != null && outlook.getDays() != null && !outlook.getDays().isEmpty()) {
            List<WeatherOutlookDTO.Day> w = outlook.getDays();
            for (int i = 0; i < w.size(); i++) {
                WeatherOutlookDTO.Day d = w.get(i);
                double rain = d.getPrecipitationMm() != null ? d.getPrecipitationMm() : 0;
                double nextRain = i + 1 < w.size() && w.get(i + 1).getPrecipitationMm() != null ? w.get(i + 1).getPrecipitationMm() : 0;
                boolean bad = "STORM".equals(d.getCondition()) || "SNOW".equals(d.getCondition());
                boolean repairOk = !bad && rain < 5;
                boolean cleaningOk = !bad && rain < 1 && nextRain < 3;
                List<PlanTask> tasks = new ArrayList<>();
                tasksPerDay.add(tasks);
                days.add(new PlanDay(d.getDate(), d.getCondition(), d.getPrecipitationMm(), d.getTemperatureMax(), repairOk, cleaningOk, tasks));
            }
        } else {
            for (int i = 0; i < 7; i++) {
                List<PlanTask> tasks = new ArrayList<>();
                tasksPerDay.add(tasks);
                days.add(new PlanDay(LocalDate.now().plusDays(i), null, null, null, true, true, tasks));
            }
        }

        List<RepairPriorityDTO> repairs = priorities.stream().filter(p -> !SOILING_TYPES.contains(p.getDefectType())).toList();
        List<RepairPriorityDTO> cleanings = priorities.stream().filter(p -> SOILING_TYPES.contains(p.getDefectType())).toList();

        int dayIdx = 0;
        int placedToday = 0;
        int unscheduled = 0;
        for (RepairPriorityDTO r : repairs) {
            while (dayIdx < days.size() && (!days.get(dayIdx).repairOk() || placedToday >= REPAIRS_PER_DAY)) {
                dayIdx++;
                placedToday = 0;
            }
            if (dayIdx >= days.size()) {
                unscheduled++;
                continue;
            }
            tasksPerDay.get(dayIdx).add(task("REPAIR", r));
            placedToday++;
        }

        LocalDate bestCleaning = null;
        int bestIdx = -1;
        for (int i = 0; i < days.size(); i++) {
            if (days.get(i).cleaningOk()) {
                bestIdx = i;
                break;
            }
        }
        if (bestIdx >= 0) {
            bestCleaning = days.get(bestIdx).date();
            for (RepairPriorityDTO c : cleanings) {
                tasksPerDay.get(bestIdx).add(task("CLEANING", c));
            }
        }

        if (outlook != null && outlook.getInspectAfterDate() != null) {
            for (int i = 0; i < days.size(); i++) {
                if (days.get(i).date().equals(outlook.getInspectAfterDate())) {
                    tasksPerDay.get(i).add(new PlanTask("INSPECT", null, null, null, null, 0, null));
                    break;
                }
            }
        }

        return new MaintenancePlan(outlook != null, bestCleaning, days, unscheduled,
                outlook != null ? outlook.getLocationName() : null);
    }

    private PlanTask task(String type, RepairPriorityDTO d) {
        return new PlanTask(type, d.getPanelId(), d.getRowNumber(), d.getColumnNumber(), d.getDefectType(),
                d.getMonthlyLossMoney(), d.getCurrency());
    }
}
