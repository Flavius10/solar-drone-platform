package com.solar.backend.controller;

import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.service.FarmAccessService;
import com.solar.backend.service.GeoreferenceService;
import com.solar.backend.service.ProductionLossService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GeoControllersTest {

    @Test
    void georeferenceGetReturnsJson() throws Exception {
        GeoreferenceService svc = mock(GeoreferenceService.class);
        when(svc.get(1L)).thenReturn(new GeoreferenceService.Georeference(45.0, 25.0, 0.0, 5.0, 3.0, 2, 4));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new GeoreferenceController(svc)).build();

        mvc.perform(get("/api/farms/1/georeference"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originLat").value(45.0))
                .andExpect(jsonPath("$.panelsTotal").value(4));
    }

    @Test
    void georeferenceMapsErrorsToHttpStatus() throws Exception {
        GeoreferenceService svc = mock(GeoreferenceService.class);
        when(svc.get(2L)).thenThrow(new AccessDeniedException("no"));
        when(svc.apply(1L)).thenThrow(new IllegalArgumentException("Set origin first"));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new GeoreferenceController(svc)).build();

        mvc.perform(get("/api/farms/2/georeference")).andExpect(status().isForbidden());
        mvc.perform(post("/api/farms/1/georeference/apply")).andExpect(status().isBadRequest());
    }

    @Test
    void geoJsonContainsOnlyGeoreferencedPanels() throws Exception {
        ProductionLossService loss = mock(ProductionLossService.class);
        RepairPriorityDTO located = new RepairPriorityDTO();
        located.setPanelId(1L);
        located.setRowNumber(1);
        located.setColumnNumber(2);
        located.setDefectType("HOTSPOT");
        located.setMonthlyLossMoney(12.5);
        located.setCurrency("EUR");
        located.setPanelLatitude(45.1);
        located.setPanelLongitude(25.2);
        RepairPriorityDTO unlocated = new RepairPriorityDTO();
        unlocated.setPanelId(2L);
        unlocated.setRowNumber(1);
        unlocated.setColumnNumber(3);
        unlocated.setDefectType("CRACK");
        when(loss.getPriorities(1L)).thenReturn(List.of(located, unlocated));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new GeoJsonController(loss, mock(FarmAccessService.class))).build();

        mvc.perform(get("/api/farms/1/defects.geojson"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("FeatureCollection"))
                .andExpect(jsonPath("$.features.length()").value(1))
                .andExpect(jsonPath("$.features[0].geometry.coordinates[0]").value(25.2))
                .andExpect(jsonPath("$.features[0].properties.defect").value("HOTSPOT"));
    }
}
