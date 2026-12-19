package com.solar.backend.service;

import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.model.WorkOrder;
import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.repository.WorkOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FarmHealthServiceTest {

    private PanelRepository panels;
    private InspectionRepository inspections;
    private WorkOrderRepository orders;
    private ProductionLossService loss;
    private FarmHealthService service;

    @BeforeEach
    void setUp() {
        panels = mock(PanelRepository.class);
        inspections = mock(InspectionRepository.class);
        orders = mock(WorkOrderRepository.class);
        loss = mock(ProductionLossService.class);
        service = new FarmHealthService(panels, inspections, orders, loss, mock(FarmAccessService.class));
        when(loss.potentialMonthlyMoney(any())).thenReturn(10.0);
    }

    private Panel panel(long id) {
        Panel p = new Panel();
        p.setId(id);
        p.setRowNumber(1);
        p.setColumnNumber((int) id);
        return p;
    }

    private Inspection inspection(Panel p, int daysAgo) {
        Inspection i = new Inspection();
        i.setPanel(p);
        i.setInspectionDate(LocalDate.now().minusDays(daysAgo));
        return i;
    }

    private RepairPriorityDTO defect(long panelId, double monthlyLoss) {
        RepairPriorityDTO d = new RepairPriorityDTO();
        d.setPanelId(panelId);
        d.setMonthlyLossMoney(monthlyLoss);
        d.setCurrency("EUR");
        return d;
    }

    @Test
    void lastInspectionDateIsTheNewestPerPanel() {
        Panel p = panel(1);
        when(inspections.findByPanel_FarmId(1L)).thenReturn(List.of(inspection(p, 40), inspection(p, 3), inspection(p, 20)));
        assertEquals(LocalDate.now().minusDays(3), service.lastInspectionDates(1L).get(1L));
    }

    @Test
    void countsNeverInspectedStaleAndFreshPanels() {
        Panel a = panel(1), b = panel(2), c = panel(3);
        when(panels.findByFarmId(1L)).thenReturn(List.of(a, b, c));
        when(inspections.findByPanel_FarmId(1L)).thenReturn(List.of(inspection(a, 2), inspection(b, 90)));
        when(loss.getPriorities(1L)).thenReturn(List.of());

        FarmHealthService.FarmHealth h = service.getHealth(1L);

        assertEquals(1, h.neverInspected());
        assertEquals(1, h.stalePanels());
        assertEquals(33.3, h.coveragePercent(), 0.1);
        assertTrue(h.recommendations().stream().anyMatch(r -> r.key().equals("INSPECT_STALE") && r.count() == 2));
    }

    @Test
    void defectsWithoutWorkOrdersAreRecommendedAndLowerTheScore() {
        Panel a = panel(1), b = panel(2);
        when(panels.findByFarmId(1L)).thenReturn(List.of(a, b));
        when(inspections.findByPanel_FarmId(1L)).thenReturn(List.of(inspection(a, 1), inspection(b, 1)));
        when(loss.getPriorities(1L)).thenReturn(List.of(defect(1, 4.0)));

        FarmHealthService.FarmHealth withoutOrder = service.getHealth(1L);
        assertTrue(withoutOrder.recommendations().stream().anyMatch(r -> r.key().equals("CREATE_WORK_ORDERS")));
        assertEquals("EUR", withoutOrder.currency());

        WorkOrder wo = new WorkOrder();
        wo.setPanel(a);
        wo.setStatus("IN_PROGRESS");
        when(orders.findByPanel_Farm_IdAndStatusIn(eq(1L), any())).thenReturn(List.of(wo));
        FarmHealthService.FarmHealth withOrder = service.getHealth(1L);
        assertTrue(withOrder.score() > withoutOrder.score());
        assertTrue(withOrder.recommendations().stream().noneMatch(r -> r.key().equals("CREATE_WORK_ORDERS")));
    }

    @Test
    void closedWorkOrdersDoNotCount() {
        Panel a = panel(1);
        when(panels.findByFarmId(1L)).thenReturn(List.of(a));
        when(inspections.findByPanel_FarmId(1L)).thenReturn(List.of(inspection(a, 1)));
        when(loss.getPriorities(1L)).thenReturn(List.of(defect(1, 4.0)));
        // the repository only returns active orders (OPEN/ASSIGNED/IN_PROGRESS); a closed one is simply not returned
        when(orders.findByPanel_Farm_IdAndStatusIn(eq(1L), any())).thenReturn(List.of());
        assertTrue(service.getHealth(1L).recommendations().stream().anyMatch(r -> r.key().equals("CREATE_WORK_ORDERS")));
    }

    @Test
    void healthyFarmGetsTheAllGoodRecommendation() {
        Panel a = panel(1);
        when(panels.findByFarmId(1L)).thenReturn(List.of(a));
        when(inspections.findByPanel_FarmId(1L)).thenReturn(List.of(inspection(a, 1)));
        when(loss.getPriorities(1L)).thenReturn(List.of());
        FarmHealthService.FarmHealth h = service.getHealth(1L);
        assertEquals("A", h.grade());
        assertEquals("ALL_GOOD", h.recommendations().get(0).key());
    }
}
