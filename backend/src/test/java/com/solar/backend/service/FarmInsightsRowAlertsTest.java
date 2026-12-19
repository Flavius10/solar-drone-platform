package com.solar.backend.service;

import com.solar.backend.model.Panel;
import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.repository.PanelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FarmInsightsRowAlertsTest {

    private ProductionLossService loss;
    private PanelRepository panels;
    private FarmInsightsService service;

    @BeforeEach
    void setUp() {
        loss = mock(ProductionLossService.class);
        panels = mock(PanelRepository.class);
        service = new FarmInsightsService(loss, mock(WeatherService.class), panels, mock(FarmAccessService.class));
    }

    private Panel panel(long id, int row, int col) {
        Panel p = new Panel();
        p.setId(id);
        p.setRowNumber(row);
        p.setColumnNumber(col);
        return p;
    }

    private RepairPriorityDTO defect(long panelId, int row, int col, String type, double monthlyLoss) {
        RepairPriorityDTO d = new RepairPriorityDTO();
        d.setPanelId(panelId);
        d.setRowNumber(row);
        d.setColumnNumber(col);
        d.setDefectType(type);
        d.setMonthlyLossMoney(monthlyLoss);
        d.setCurrency("EUR");
        return d;
    }

    @Test
    void rowWithManyDefectsRaisesAlertAndSparseRowDoesNot() {
        List<Panel> all = new ArrayList<>();
        long id = 1;
        for (int c = 1; c <= 5; c++) all.add(panel(id++, 1, c));    // row 1: 5 panels
        for (int c = 1; c <= 10; c++) all.add(panel(id++, 2, c));   // row 2: 10 panels
        when(panels.findByFarmId(1L)).thenReturn(all);
        when(loss.getPriorities(1L)).thenReturn(List.of(
                defect(1, 1, 1, "HOTSPOT", 10), defect(2, 1, 2, "HOTSPOT", 12), defect(3, 1, 3, "HOTSPOT", 8),
                defect(6, 2, 1, "CRACK", 5), defect(7, 2, 2, "CRACK", 5)));

        List<FarmInsightsService.RowAlert> alerts = service.getRowAlerts(1L);

        assertEquals(1, alerts.size());
        FarmInsightsService.RowAlert a = alerts.get(0);
        assertEquals(1, a.rowNumber());
        assertEquals(3, a.defectiveCount());
        assertEquals(60.0, a.sharePercent(), 0.01);
        assertEquals("HOTSPOT", a.dominantDefect());
        assertEquals(30.0, a.monthlyLoss(), 0.01);
        assertTrue(a.contiguous());
        assertNotNull(a.probableCause());
    }

    @Test
    void singleDefectNeverRaisesAlert() {
        when(panels.findByFarmId(1L)).thenReturn(List.of(panel(1, 1, 1), panel(2, 1, 2)));
        when(loss.getPriorities(1L)).thenReturn(List.of(defect(1, 1, 1, "HOTSPOT", 10)));
        assertTrue(service.getRowAlerts(1L).isEmpty());
    }

    @Test
    void gapInColumnsMeansNotContiguous() {
        List<Panel> all = new ArrayList<>();
        for (int c = 1; c <= 6; c++) all.add(panel(c, 1, c));
        when(panels.findByFarmId(1L)).thenReturn(all);
        when(loss.getPriorities(1L)).thenReturn(List.of(
                defect(1, 1, 1, "SOILING_LIGHT", 3), defect(3, 1, 3, "SOILING_LIGHT", 3), defect(6, 1, 6, "SOILING_LIGHT", 3)));
        List<FarmInsightsService.RowAlert> alerts = service.getRowAlerts(1L);
        assertEquals(1, alerts.size());
        assertFalse(alerts.get(0).contiguous());
    }
}
