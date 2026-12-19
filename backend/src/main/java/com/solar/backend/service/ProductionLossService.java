package com.solar.backend.service;

import com.solar.backend.model.Currency;
import com.solar.backend.model.DefectType;
import com.solar.backend.model.Farm;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.repository.InspectionRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ProductionLossService {

    private static final double DEFAULT_ENERGY_PRICE_USD_PER_KWH = 0.15;
    private static final double DEFAULT_PEAK_SUN_HOURS = 3.5;
    private static final double PERFORMANCE_RATIO = 0.8;
    private static final double DAYS_PER_MONTH = 30.0;

    private final InspectionRepository inspectionRepository;
    private final CurrencyService currencyService;
    private final FarmAccessService farmAccessService;
    private final QuoteService quoteService;

    public ProductionLossService(InspectionRepository inspectionRepository,
                                 CurrencyService currencyService,
                                 FarmAccessService farmAccessService,
                                 QuoteService quoteService) {
        this.quoteService = quoteService;
        this.inspectionRepository = inspectionRepository;
        this.currencyService = currencyService;
        this.farmAccessService = farmAccessService;
    }

    public record LossEstimate(double monthlyKwh, double monthlyMoney, Double paybackDays) {
    }

    public double lossFraction(DefectType type) {
        return switch (type) {
            case CRACK -> 0.15;
            case DIODE_FAILURE -> 0.33;
            case HOTSPOT -> 0.20;
            case PID_EFFECT -> 0.30;
            case OBSTRUCTION -> 0.25;
            case SOILING_LIGHT -> 0.04;
            case SOILING_MODERATE -> 0.10;
            case SOILING_HEAVY -> 0.20;
            case BIRD_DROPPINGS -> 0.08;
            case NONE -> 0.0;
        };
    }

    /** What a perfectly healthy panel earns per month (same assumptions as the loss estimate). */
    public double potentialMonthlyMoney(Panel panel) {
        Farm farm = panel.getFarm();
        Currency currency = farm != null && farm.getCurrency() != null ? farm.getCurrency() : Currency.USD;
        double sunHours = farm != null && farm.getPeakSunHours() != null ? farm.getPeakSunHours() : DEFAULT_PEAK_SUN_HOURS;
        double price = farm != null && farm.getEnergyPricePerKwh() != null
                ? farm.getEnergyPricePerKwh()
                : currencyService.fromUsd(DEFAULT_ENERGY_PRICE_USD_PER_KWH, currency);
        return panel.getEffectiveWattage() / 1000.0 * sunHours * DAYS_PER_MONTH * PERFORMANCE_RATIO * price;
    }

    public LossEstimate estimate(DefectType type, Panel panel, double repairCost) {
        Farm farm = panel.getFarm();
        Currency currency = farm != null && farm.getCurrency() != null ? farm.getCurrency() : Currency.USD;
        double sunHours = farm != null && farm.getPeakSunHours() != null ? farm.getPeakSunHours() : DEFAULT_PEAK_SUN_HOURS;
        double price = farm != null && farm.getEnergyPricePerKwh() != null
                ? farm.getEnergyPricePerKwh()
                : currencyService.fromUsd(DEFAULT_ENERGY_PRICE_USD_PER_KWH, currency);

        double kwhPerMonth = panel.getEffectiveWattage() / 1000.0 * sunHours * DAYS_PER_MONTH
                * PERFORMANCE_RATIO * lossFraction(type);
        double moneyPerMonth = kwhPerMonth * price;
        Double payback = moneyPerMonth > 0 ? repairCost / (moneyPerMonth / DAYS_PER_MONTH) : null;
        return new LossEstimate(round2(kwhPerMonth), round2(moneyPerMonth), payback != null ? round1(payback) : null);
    }

    public List<RepairPriorityDTO> getPriorities(Long farmId) {
        if (farmId != null) {
            farmAccessService.requireAccess(farmId);
        }
        List<Inspection> all = farmId != null
                ? inspectionRepository.findByPanel_FarmId(farmId)
                : inspectionRepository.findAll();

        Map<Long, Inspection> latestByPanel = new LinkedHashMap<>();
        for (Inspection inspection : all) {
            Panel panel = inspection.getPanel();
            if (panel == null || panel.getFarm() == null) continue;
            if (!farmAccessService.hasAccess(panel.getFarm().getId())) continue;
            Inspection current = latestByPanel.get(panel.getId());
            if (current == null || inspection.getId() > current.getId()) {
                latestByPanel.put(panel.getId(), inspection);
            }
        }

        List<RepairPriorityDTO> result = new ArrayList<>();
        for (Inspection inspection : latestByPanel.values()) {
            if (!"DEFECT".equals(inspection.getStatus())) continue;
            if (inspection.getProcessingStatus() != null && !"COMPLETE".equals(inspection.getProcessingStatus())) continue;
            DefectType type = DefectType.fromString(inspection.getDefectType());
            if (type == DefectType.NONE) continue;

            Panel panel = inspection.getPanel();
            double cost = inspection.getEstimatedRepairCost() != null ? inspection.getEstimatedRepairCost() : 0.0;
            String costSource = "ESTIMATE";
            int quoteCount = 0;
            QuoteService.Median quoted = quoteService.medianFor(panel.getId(), type.name());
            if (quoted != null) {
                cost = quoted.value();
                costSource = "QUOTES";
                quoteCount = quoted.count();
            }
            LossEstimate loss = estimate(type, panel, cost);
            double annualLoss = loss.monthlyMoney() * 12.0;
            double score = round2(annualLoss / Math.max(cost, 1.0));

            RepairPriorityDTO dto = new RepairPriorityDTO();
            dto.setInspectionId(inspection.getId());
            dto.setPanelId(panel.getId());
            dto.setFarmId(panel.getFarm().getId());
            dto.setRowNumber(panel.getRowNumber());
            dto.setColumnNumber(panel.getColumnNumber());
            dto.setPanelLatitude(panel.getLatitude());
            dto.setPanelLongitude(panel.getLongitude());
            dto.setPanelLabel(panel.getLabel());
            dto.setDefectType(type.name());
            dto.setConfidence(inspection.getConfidenceScore());
            dto.setWattage(panel.getEffectiveWattage());
            dto.setCurrency(inspection.getCostCurrency() != null ? inspection.getCostCurrency()
                    : (panel.getFarm().getCurrency() != null ? panel.getFarm().getCurrency().name() : "USD"));
            dto.setRepairCost(round2(cost));
            dto.setCostSource(costSource);
            dto.setQuoteCount(quoteCount);
            dto.setMonthlyLossKwh(loss.monthlyKwh());
            dto.setMonthlyLossMoney(loss.monthlyMoney());
            dto.setPaybackDays(loss.paybackDays());
            dto.setPriorityScore(score);
            dto.setWarrantyEndDate(panel.getWarrantyEndDate());
            dto.setUnderWarranty(panel.getWarrantyEndDate() != null ? panel.isUnderWarranty() : null);
            result.add(dto);
        }

        result.sort(Comparator.comparing(RepairPriorityDTO::getPriorityScore).reversed()
                .thenComparing(Comparator.comparing(RepairPriorityDTO::getMonthlyLossMoney).reversed()));
        for (int i = 0; i < result.size(); i++) {
            result.get(i).setRank(i + 1);
        }
        return result;
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
