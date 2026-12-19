package com.solar.backend.service;

import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.model.dto.WeatherOutlookDTO;
import com.solar.backend.repository.PanelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FarmInsightsMaintenancePlanTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    private ProductionLossService loss;
    private WeatherService weather;
    private FarmInsightsService service;

    @BeforeEach
    void setUp() {
        loss = mock(ProductionLossService.class);
        weather = mock(WeatherService.class);
        service = new FarmInsightsService(loss, weather, mock(PanelRepository.class), mock(FarmAccessService.class));
    }

    private RepairPriorityDTO item(long panelId, String type) {
        RepairPriorityDTO d = new RepairPriorityDTO();
        d.setPanelId(panelId);
        d.setRowNumber(1);
        d.setColumnNumber((int) panelId);
        d.setDefectType(type);
        d.setMonthlyLossMoney(10.0);
        d.setCurrency("EUR");
        return d;
    }

    private WeatherOutlookDTO.Day day(int offset, double rain, String condition) {
        return new WeatherOutlookDTO.Day(TODAY.plusDays(offset), rain, 20.0, 0, condition);
    }

    private WeatherOutlookDTO outlook(List<WeatherOutlookDTO.Day> days, LocalDate inspectAfter) {
        return new WeatherOutlookDTO("Test", days, null, null, inspectAfter);
    }

    private long count(FarmInsightsService.PlanDay d, String type) {
        return d.tasks().stream().filter(t -> t.type().equals(type)).count();
    }

    @Test
    void repairsAreCappedPerDayAndSkipBadWeather() {
        List<RepairPriorityDTO> repairs = new ArrayList<>();
        for (int i = 1; i <= 6; i++) repairs.add(item(i, "HOTSPOT"));
        when(loss.getPriorities(1L)).thenReturn(repairs);
        when(weather.getOutlook(1L)).thenReturn(outlook(List.of(
                day(0, 0, "CLEAR"), day(1, 12, "STORM"), day(2, 0, "CLEAR")), null));

        FarmInsightsService.MaintenancePlan plan = service.getMaintenancePlan(1L);

        assertTrue(plan.weatherAvailable());
        assertEquals(4, count(plan.days().get(0), "REPAIR"));
        assertEquals(0, count(plan.days().get(1), "REPAIR"));
        assertEquals(2, count(plan.days().get(2), "REPAIR"));
        assertEquals(0, plan.unscheduledRepairs());
    }

    @Test
    void overflowRepairsAreCountedAsUnscheduled() {
        List<RepairPriorityDTO> repairs = new ArrayList<>();
        for (int i = 1; i <= 6; i++) repairs.add(item(i, "CRACK"));
        when(loss.getPriorities(1L)).thenReturn(repairs);
        when(weather.getOutlook(1L)).thenReturn(outlook(List.of(day(0, 0, "CLEAR")), null));

        assertEquals(2, service.getMaintenancePlan(1L).unscheduledRepairs());
    }

    @Test
    void cleaningGoesOnFirstDryDayWithoutRainAfter() {
        when(loss.getPriorities(1L)).thenReturn(List.of(item(1, "SOILING_HEAVY"), item(2, "BIRD_DROPPINGS")));
        when(weather.getOutlook(1L)).thenReturn(outlook(List.of(
                day(0, 0, "CLEAR"),    // next day rains 8 mm -> not good for cleaning
                day(1, 8, "RAIN"),
                day(2, 0, "CLEAR"),
                day(3, 0, "CLEAR")), null));

        FarmInsightsService.MaintenancePlan plan = service.getMaintenancePlan(1L);

        assertEquals(TODAY.plusDays(2), plan.bestCleaningDate());
        assertEquals(2, count(plan.days().get(2), "CLEANING"));
        assertEquals(0, count(plan.days().get(0), "CLEANING"));
    }

    @Test
    void postStormInspectionIsScheduled() {
        when(loss.getPriorities(1L)).thenReturn(List.of());
        when(weather.getOutlook(1L)).thenReturn(outlook(List.of(
                day(0, 0, "CLEAR"), day(1, 20, "STORM"), day(2, 0, "CLEAR")), TODAY.plusDays(2)));

        FarmInsightsService.MaintenancePlan plan = service.getMaintenancePlan(1L);
        assertEquals(1, count(plan.days().get(2), "INSPECT"));
    }

    @Test
    void worksWithoutWeatherData() {
        when(loss.getPriorities(1L)).thenReturn(List.of(item(1, "HOTSPOT")));
        when(weather.getOutlook(1L)).thenThrow(new IllegalStateException("no weather"));

        FarmInsightsService.MaintenancePlan plan = service.getMaintenancePlan(1L);

        assertFalse(plan.weatherAvailable());
        assertEquals(7, plan.days().size());
        assertEquals(1, count(plan.days().get(0), "REPAIR"));
    }
}
