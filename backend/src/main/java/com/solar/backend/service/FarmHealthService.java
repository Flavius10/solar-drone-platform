package com.solar.backend.service;

import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.model.WorkOrder;
import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.repository.WorkOrderRepository;
import com.solar.backend.util.HealthScoreCalculator;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One number (A-E) for how healthy a farm is, why, and what to do next.
 */
@Service
public class FarmHealthService {

    public static final int STALE_DAYS = 30;
    private static final Set<String> ACTIVE_WORK_ORDERS = Set.of("OPEN", "ASSIGNED", "IN_PROGRESS");

    public record Part(String key, double score, int weight) {
    }

    public record Recommendation(String key, int count) {
    }

    public record FarmHealth(double score, String grade, List<Part> parts, int totalPanels, int defectivePanels,
                             int neverInspected, int stalePanels, double coveragePercent, double monthlyLoss,
                             String currency, int staleDays, List<Recommendation> recommendations) {
    }

    private final PanelRepository panelRepository;
    private final InspectionRepository inspectionRepository;
    private final WorkOrderRepository workOrderRepository;
    private final ProductionLossService productionLossService;
    private final FarmAccessService farmAccessService;

    public FarmHealthService(PanelRepository panelRepository, InspectionRepository inspectionRepository,
                             WorkOrderRepository workOrderRepository, ProductionLossService productionLossService,
                             FarmAccessService farmAccessService) {
        this.panelRepository = panelRepository;
        this.inspectionRepository = inspectionRepository;
        this.workOrderRepository = workOrderRepository;
        this.productionLossService = productionLossService;
        this.farmAccessService = farmAccessService;
    }

    /** Last inspection date per panel id (panels never inspected are absent). */
    public Map<Long, LocalDate> lastInspectionDates(Long farmId) {
        Map<Long, LocalDate> last = new HashMap<>();
        for (Inspection i : inspectionRepository.findByPanel_FarmId(farmId)) {
            if (i.getPanel() == null || i.getInspectionDate() == null) continue;
            last.merge(i.getPanel().getId(), i.getInspectionDate(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return last;
    }

    public FarmHealth getHealth(Long farmId) {
        farmAccessService.requireAccess(farmId);
        List<Panel> panels = panelRepository.findByFarmId(farmId);
        Map<Long, LocalDate> last = lastInspectionDates(farmId);
        LocalDate cutoff = LocalDate.now().minusDays(STALE_DAYS);

        int never = 0, stale = 0, fresh = 0;
        double potential = 0;
        for (Panel p : panels) {
            potential += productionLossService.potentialMonthlyMoney(p);
            LocalDate d = last.get(p.getId());
            if (d == null) never++;
            else if (d.isBefore(cutoff)) stale++;
            else fresh++;
        }

        List<RepairPriorityDTO> defects = productionLossService.getPriorities(farmId);
        double loss = 0;
        Set<Long> defectPanels = new HashSet<>();
        String currency = null;
        for (RepairPriorityDTO d : defects) {
            loss += d.getMonthlyLossMoney() == null ? 0 : d.getMonthlyLossMoney();
            defectPanels.add(d.getPanelId());
            if (currency == null) currency = d.getCurrency();
        }

        Set<Long> panelsWithOrder = new HashSet<>();
        for (WorkOrder wo : workOrderRepository.findByPanel_Farm_IdAndStatusIn(farmId, ACTIVE_WORK_ORDERS)) {
            if (wo.getPanel() != null) {
                panelsWithOrder.add(wo.getPanel().getId());
            }
        }
        int covered = 0;
        for (Long id : defectPanels) if (panelsWithOrder.contains(id)) covered++;

        HealthScoreCalculator.Result r = HealthScoreCalculator.calculate(new HealthScoreCalculator.Input(
                panels.size(), defectPanels.size(), fresh, loss, potential, covered));

        List<Part> parts = new ArrayList<>();
        for (HealthScoreCalculator.Component c : r.components) parts.add(new Part(c.key, c.score, c.weight));

        List<Recommendation> recs = new ArrayList<>();
        int uncovered = defectPanels.size() - covered;
        if (uncovered > 0) recs.add(new Recommendation("CREATE_WORK_ORDERS", uncovered));
        if (never + stale > 0) recs.add(new Recommendation("INSPECT_STALE", never + stale));
        if (!defectPanels.isEmpty() && loss > 0) recs.add(new Recommendation("FIX_TOP_LOSSES", defectPanels.size()));
        if (recs.isEmpty()) recs.add(new Recommendation("ALL_GOOD", 0));

        double coverage = panels.isEmpty() ? 0 : Math.round(1000.0 * fresh / panels.size()) / 10.0;
        return new FarmHealth(r.score, r.grade, parts, panels.size(), defectPanels.size(), never, stale, coverage,
                Math.round(loss * 100.0) / 100.0, currency == null ? "USD" : currency, STALE_DAYS, recs);
    }
}
