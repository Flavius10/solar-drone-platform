package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.Panel;
import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.repository.FarmRepository;
import com.solar.backend.repository.PanelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FlightPlanServiceTest {

    private FarmRepository farms;
    private PanelRepository panels;
    private FarmHealthService health;
    private ProductionLossService loss;
    private FlightPlanService service;
    private Farm farm;

    @BeforeEach
    void setUp() {
        farms = mock(FarmRepository.class);
        panels = mock(PanelRepository.class);
        health = mock(FarmHealthService.class);
        loss = mock(ProductionLossService.class);
        service = new FlightPlanService(farms, panels, mock(FarmAccessService.class), health, loss);
        farm = new Farm();
        farm.setId(1L);
        farm.setName("Nord");
        farm.setGeoOriginLat(45.0);
        farm.setGeoOriginLon(25.0);
        farm.setGeoBearingDeg(0.0);
        farm.setGeoRowSpacingM(5.0);
        farm.setGeoColSpacingM(3.0);
        when(farms.findById(1L)).thenReturn(Optional.of(farm));
        List<Panel> grid = new ArrayList<>();
        long id = 1;
        for (int r = 1; r <= 4; r++) for (int c = 1; c <= 5; c++) grid.add(panel(id++, r, c));
        when(panels.findByFarmId(1L)).thenReturn(grid);
        when(health.lastInspectionDates(1L)).thenReturn(Map.of());
        when(loss.getPriorities(1L)).thenReturn(List.of());
    }

    private Panel panel(long id, int r, int c) {
        Panel p = new Panel();
        p.setId(id);
        p.setRowNumber(r);
        p.setColumnNumber(c);
        p.setLatitude(45.0 + r * 1e-5);
        p.setLongitude(25.0 + c * 1e-5);
        return p;
    }

    private FlightPlanService.Request req(String focus) {
        return new FlightPlanService.Request(null, null, null, null, null, focus);
    }

    @Test
    void requiresGeoreference() {
        farm.setGeoOriginLat(null);
        assertThrows(IllegalArgumentException.class, () -> service.plan(1L, req("ALL")));
    }

    @Test
    void fullSurveyReturnsPlanStatsAndPanelDots() {
        FlightPlanService.FlightPlanDTO dto = service.plan(1L, req(null));
        assertEquals("ALL", dto.focus());
        assertNull(dto.focusRows());
        assertEquals(20, dto.panels().size());
        assertTrue(dto.lanes() >= 1);
        assertTrue(dto.batteriesNeeded() >= 1);
    }

    @Test
    void defectFocusFliesOnlyRowsWithDefects() {
        RepairPriorityDTO d = new RepairPriorityDTO();
        d.setPanelId(12L);   // row 3, column 2
        when(loss.getPriorities(1L)).thenReturn(List.of(d));
        when(health.lastInspectionDates(1L)).thenReturn(allFresh());

        FlightPlanService.FlightPlanDTO dto = service.plan(1L, req("defects"));

        assertEquals(List.of(3), dto.focusRows());
        assertEquals(1, dto.lanes());
        assertEquals(1, dto.panels().stream().filter(p -> p.state().equals("DEFECT")).count());
    }

    @Test
    void staleFocusUsesInspectionAge() {
        Map<Long, LocalDate> dates = allFresh();
        dates.put(7L, LocalDate.now().minusDays(100));    // row 2
        dates.remove(20L);                                // row 4, never inspected
        when(health.lastInspectionDates(1L)).thenReturn(dates);
        assertEquals(List.of(2, 4), service.plan(1L, req("STALE")).focusRows());
    }

    @Test
    void focusWithNothingToDoIsAnError() {
        when(health.lastInspectionDates(1L)).thenReturn(allFresh());
        assertThrows(IllegalArgumentException.class, () -> service.plan(1L, req("DEFECTS")));
    }

    @Test
    void unknownFocusAndFormatAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.plan(1L, req("whatever")));
        assertThrows(IllegalArgumentException.class, () -> service.export(1L, req("ALL"), "pdf"));
    }

    @Test
    void exportsAllThreeFormats() {
        assertTrue(service.export(1L, req("ALL"), "kml").contains("<kml"));
        assertTrue(service.export(1L, req("ALL"), "GeoJSON").contains("FeatureCollection"));
        assertTrue(service.export(1L, req("ALL"), "litchi").startsWith("latitude,longitude"));
    }

    private Map<Long, LocalDate> allFresh() {
        Map<Long, LocalDate> m = new java.util.HashMap<>();
        for (long i = 1; i <= 20; i++) m.put(i, LocalDate.now().minusDays(1));
        return m;
    }
}
