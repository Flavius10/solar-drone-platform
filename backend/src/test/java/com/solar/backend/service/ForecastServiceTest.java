package com.solar.backend.service;

import com.solar.backend.model.DefectType;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ForecastServiceTest {

    private PanelRepository panels;
    private InspectionRepository inspections;
    private ProductionLossService loss;
    private ForecastService service;
    private final List<Inspection> all = new ArrayList<>();

    @BeforeEach
    void setUp() {
        panels = mock(PanelRepository.class);
        inspections = mock(InspectionRepository.class);
        loss = mock(ProductionLossService.class);
        service = new ForecastService(panels, inspections, loss, mock(FarmAccessService.class));
        when(loss.potentialMonthlyMoney(any())).thenReturn(100.0);
        when(loss.lossFraction(any())).thenAnswer(inv -> inv.getArgument(0) == DefectType.NONE ? 0.0 : 0.2);
        when(inspections.findByPanel_FarmId(1L)).thenReturn(all);
    }

    private Panel panel(long id) {
        Panel p = new Panel();
        p.setId(id);
        p.setRowNumber(1);
        p.setColumnNumber((int) id);
        return p;
    }

    private void add(Panel p, int daysAgo, boolean defect) {
        Inspection i = new Inspection();
        i.setId((long) all.size() + 1);
        i.setPanel(p);
        i.setInspectionDate(LocalDate.now().minusDays(daysAgo));
        i.setStatus(defect ? "DEFECT" : "OK");
        i.setDefectType(defect ? "CRACK" : "NONE");
        i.setProcessingStatus("COMPLETE");
        all.add(i);
    }

    @Test
    void panelThatBecameDefectiveIsAtRiskWithProjectedExtraLoss() {
        Panel a = panel(1);
        when(panels.findByFarmId(1L)).thenReturn(List.of(a));
        add(a, 100, false);
        add(a, 70, false);
        add(a, 40, true);
        add(a, 10, true);

        ForecastService.Forecast f = service.forecast(1L);

        assertEquals(1, f.worsening());
        assertEquals(1, f.atRisk().size());
        ForecastService.AtRiskPanel r = f.atRisk().get(0);
        assertEquals("CRACK", r.lastDefect());
        assertEquals(0.2, r.currentSeverity(), 1e-9);
        assertTrue(r.projectedSeverity() >= r.currentSeverity());
        assertEquals(20.0, f.currentMonthlyLoss(), 0.01);
        assertTrue(f.projectedMonthlyLoss() >= f.currentMonthlyLoss());
    }

    @Test
    void stableAndFixedPanelsAreNotFlagged() {
        Panel healthy = panel(1), fixed = panel(2);
        when(panels.findByFarmId(1L)).thenReturn(List.of(healthy, fixed));
        for (int d : new int[]{90, 60, 30, 5}) add(healthy, d, false);
        add(fixed, 90, true);
        add(fixed, 60, true);
        add(fixed, 30, false);
        add(fixed, 5, false);

        ForecastService.Forecast f = service.forecast(1L);

        assertEquals(0, f.worsening());
        assertTrue(f.atRisk().isEmpty());
        assertEquals(1, f.improving());
        assertEquals(1, f.stable());
        assertEquals(0.0, f.currentMonthlyLoss(), 0.01);
    }

    @Test
    void panelsWithTooFewInspectionsAreCountedSeparatelyAndKeepTheirCurrentLoss() {
        Panel a = panel(1);
        when(panels.findByFarmId(1L)).thenReturn(List.of(a));
        add(a, 20, false);
        add(a, 2, true);

        ForecastService.Forecast f = service.forecast(1L);

        assertEquals(1, f.insufficientData());
        assertEquals(20.0, f.currentMonthlyLoss(), 0.01);
        assertEquals(20.0, f.projectedMonthlyLoss(), 0.01);
    }

    @Test
    void unfinishedOrUnknownInspectionsAreIgnored() {
        Panel a = panel(1);
        when(panels.findByFarmId(1L)).thenReturn(List.of(a));
        add(a, 10, true);
        all.get(0).setProcessingStatus("PROCESSING");
        add(a, 5, false);
        all.get(1).setStatus("PENDING");
        assertEquals(0, service.forecast(1L).panelsAnalyzed());
    }

    @Test
    void monthlySeriesCountsEachPanelOncePerMonthAndProjectsThreeMonths() {
        Panel a = panel(1), b = panel(2);
        when(panels.findByFarmId(1L)).thenReturn(List.of(a, b));
        // one inspection per panel in each of the last 4 months; b becomes defective from month 3
        for (int m = 3; m >= 0; m--) {
            int days = m * 31 + 3;
            add(a, days, false);
            add(b, days, m <= 1);
        }

        ForecastService.Forecast f = service.forecast(1L);

        assertTrue(f.history().size() >= 4);
        ForecastService.MonthPoint last = f.history().get(f.history().size() - 1);
        assertEquals(2, last.inspected());
        assertEquals(1, last.defects());
        assertEquals(0.5, last.defectRate(), 1e-9);
        assertEquals(3, f.projection().size());
        assertTrue(f.projection().get(0).defectRate() <= 1.0);
        assertNotEquals("INSUFFICIENT_DATA", f.farmTrend());
    }

    @Test
    void emptyFarmGivesAnEmptyForecast() {
        when(panels.findByFarmId(1L)).thenReturn(List.of());
        ForecastService.Forecast f = service.forecast(1L);
        assertTrue(f.history().isEmpty());
        assertTrue(f.projection().isEmpty());
        assertEquals("INSUFFICIENT_DATA", f.farmTrend());
        assertEquals(0, f.panelsAnalyzed());
    }
}
