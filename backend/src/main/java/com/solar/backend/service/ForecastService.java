package com.solar.backend.service;

import com.solar.backend.model.DefectType;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.util.DegradationForecaster;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Where the farm is heading: monthly defect rate with a 3-month projection, and the panels that are getting worse.
 * Straight-line trends over the inspection history - useful with a few months of data, not a crystal ball.
 */
@Service
public class ForecastService {

    public static final int HORIZON_DAYS = 90;
    private static final int MAX_AT_RISK = 20;

    public record MonthPoint(String month, double defectRate, int inspected, int defects) {
    }

    public record MonthProjection(String month, double defectRate) {
    }

    public record AtRiskPanel(Long panelId, Integer rowNumber, Integer columnNumber, String label, String lastDefect,
                              double currentSeverity, double projectedSeverity, double addedMonthlyLoss,
                              double slopePer30Days, int inspections) {
    }

    public record Forecast(List<MonthPoint> history, List<MonthProjection> projection, String farmTrend,
                           double currentMonthlyLoss, double projectedMonthlyLoss, String currency, int horizonDays,
                           int panelsAnalyzed, int worsening, int stable, int improving, int insufficientData,
                           List<AtRiskPanel> atRisk) {
    }

    private final PanelRepository panelRepository;
    private final InspectionRepository inspectionRepository;
    private final ProductionLossService productionLossService;
    private final FarmAccessService farmAccessService;

    public ForecastService(PanelRepository panelRepository, InspectionRepository inspectionRepository,
                           ProductionLossService productionLossService, FarmAccessService farmAccessService) {
        this.panelRepository = panelRepository;
        this.inspectionRepository = inspectionRepository;
        this.productionLossService = productionLossService;
        this.farmAccessService = farmAccessService;
    }

    private static boolean usable(Inspection i) {
        if (i.getPanel() == null || i.getInspectionDate() == null || i.getStatus() == null) return false;
        if (i.getProcessingStatus() != null && !"COMPLETE".equals(i.getProcessingStatus())) return false;
        return "DEFECT".equals(i.getStatus()) || "OK".equals(i.getStatus());
    }

    private double severity(Inspection i) {
        if (!"DEFECT".equals(i.getStatus())) return 0.0;
        return productionLossService.lossFraction(DefectType.fromString(i.getDefectType()));
    }

    public Forecast forecast(Long farmId) {
        farmAccessService.requireAccess(farmId);
        List<Panel> panels = panelRepository.findByFarmId(farmId);
        Map<Long, List<Inspection>> byPanel = new HashMap<>();
        for (Inspection i : inspectionRepository.findByPanel_FarmId(farmId)) {
            if (usable(i)) byPanel.computeIfAbsent(i.getPanel().getId(), k -> new ArrayList<>()).add(i);
        }

        double currentLoss = 0, projectedLoss = 0;
        int worsening = 0, stable = 0, improving = 0, insufficient = 0, analyzed = 0;
        String currency = "USD";
        List<AtRiskPanel> atRisk = new ArrayList<>();

        for (Panel p : panels) {
            List<Inspection> list = byPanel.get(p.getId());
            if (list == null || list.isEmpty()) continue;
            analyzed++;
            if (p.getFarm() != null && p.getFarm().getCurrency() != null) currency = p.getFarm().getCurrency().name();

            List<DegradationForecaster.Point> series = new ArrayList<>();
            Inspection newest = null;
            for (Inspection i : list) {
                series.add(new DegradationForecaster.Point(i.getInspectionDate(), severity(i)));
                if (newest == null || i.getInspectionDate().isAfter(newest.getInspectionDate())
                        || (i.getInspectionDate().isEqual(newest.getInspectionDate()) && i.getId() != null
                        && newest.getId() != null && i.getId() > newest.getId())) {
                    newest = i;
                }
            }
            DegradationForecaster.Result r = DegradationForecaster.analyze(series, HORIZON_DAYS);
            double potential = productionLossService.potentialMonthlyMoney(p);
            double current = severity(newest);
            currentLoss += current * potential;
            projectedLoss += r.projected * potential;

            switch (r.trend) {
                case "WORSENING" -> worsening++;
                case "IMPROVING" -> improving++;
                case "STABLE" -> stable++;
                default -> insufficient++;
            }
            if ("WORSENING".equals(r.trend)) {
                String lastDefect = "DEFECT".equals(newest.getStatus()) ? newest.getDefectType() : null;
                atRisk.add(new AtRiskPanel(p.getId(), p.getRowNumber(), p.getColumnNumber(), p.getLabel(), lastDefect,
                        round3(current), round3(r.projected), round2((r.projected - current) * potential),
                        round3(r.slopePer30Days), r.points));
            }
        }
        atRisk.sort(Comparator.comparingDouble(AtRiskPanel::addedMonthlyLoss).reversed());
        if (atRisk.size() > MAX_AT_RISK) atRisk = new ArrayList<>(atRisk.subList(0, MAX_AT_RISK));

        // farm level: share of inspected panels with a defect, per month (each panel's latest inspection of the month)
        Map<YearMonth, Map<Long, Inspection>> months = new TreeMap<>();
        for (List<Inspection> list : byPanel.values()) {
            for (Inspection i : list) {
                Map<Long, Inspection> m = months.computeIfAbsent(YearMonth.from(i.getInspectionDate()), k -> new HashMap<>());
                Inspection prev = m.get(i.getPanel().getId());
                if (prev == null || i.getInspectionDate().isAfter(prev.getInspectionDate())) m.put(i.getPanel().getId(), i);
            }
        }
        List<MonthPoint> history = new ArrayList<>();
        for (Map.Entry<YearMonth, Map<Long, Inspection>> e : months.entrySet()) {
            int inspected = e.getValue().size();
            int defects = (int) e.getValue().values().stream().filter(i -> "DEFECT".equals(i.getStatus())).count();
            history.add(new MonthPoint(e.getKey().toString(), round3(inspected == 0 ? 0 : (double) defects / inspected),
                    inspected, defects));
        }

        double[] rates = history.stream().mapToDouble(MonthPoint::defectRate).toArray();
        double[] future = DegradationForecaster.project(rates, 3);
        List<MonthProjection> projection = new ArrayList<>();
        YearMonth lastMonth = history.isEmpty() ? YearMonth.from(LocalDate.now()) : YearMonth.parse(history.get(history.size() - 1).month());
        for (int k = 0; k < future.length && !history.isEmpty(); k++) {
            projection.add(new MonthProjection(lastMonth.plusMonths(k + 1).toString(), round3(future[k])));
        }

        String farmTrend = "INSUFFICIENT_DATA";
        if (history.size() >= 3) {
            double change = future[future.length - 1] - rates[rates.length - 1];
            farmTrend = change > 0.02 ? "WORSENING" : change < -0.02 ? "IMPROVING" : "STABLE";
        }

        return new Forecast(history, projection, farmTrend, round2(currentLoss), round2(projectedLoss), currency,
                HORIZON_DAYS, analyzed, worsening, stable, improving, insufficient, atRisk);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
