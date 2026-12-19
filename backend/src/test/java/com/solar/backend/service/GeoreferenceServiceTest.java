package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.Panel;
import com.solar.backend.repository.FarmRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.util.GeoUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GeoreferenceServiceTest {

    private FarmRepository farms;
    private PanelRepository panels;
    private GeoreferenceService service;
    private Farm farm;

    @BeforeEach
    void setUp() {
        farms = mock(FarmRepository.class);
        panels = mock(PanelRepository.class);
        service = new GeoreferenceService(farms, panels, mock(FarmAccessService.class), mock(AuditLogService.class));
        farm = new Farm();
        farm.setId(1L);
        farm.setName("F");
        when(farms.findById(1L)).thenReturn(Optional.of(farm));
    }

    private Panel panel(int row, int col) {
        Panel p = new Panel();
        p.setRowNumber(row);
        p.setColumnNumber(col);
        return p;
    }

    private GeoreferenceService.Georeference body(Double lat, Double lon, Double bearing, Double rs, Double cs) {
        return new GeoreferenceService.Georeference(lat, lon, bearing, rs, cs, null, null);
    }

    @Test
    void applyRequiresConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> service.apply(1L));
    }

    @Test
    void applyAssignsCoordinatesFromGrid() {
        farm.setGeoOriginLat(45.0);
        farm.setGeoOriginLon(25.0);
        farm.setGeoBearingDeg(0.0);
        farm.setGeoRowSpacingM(5.0);
        farm.setGeoColSpacingM(3.0);
        Panel origin = panel(1, 1);
        Panel far = panel(1, 11); // 30 m along the column direction (north)
        when(panels.findByFarmId(1L)).thenReturn(List.of(origin, far));

        service.apply(1L);

        assertEquals(45.0, origin.getLatitude(), 1e-9);
        assertEquals(30.0, GeoUtil.haversineMeters(45.0, 25.0, far.getLatitude(), far.getLongitude()), 0.2);
        verify(panels).saveAll(any());
    }

    @Test
    void saveValidatesRanges() {
        assertThrows(IllegalArgumentException.class, () -> service.save(1L, body(95.0, 25.0, 0.0, 5.0, 3.0)));
        assertThrows(IllegalArgumentException.class, () -> service.save(1L, body(45.0, 200.0, 0.0, 5.0, 3.0)));
        assertThrows(IllegalArgumentException.class, () -> service.save(1L, body(45.0, 25.0, 0.0, 0.0, 3.0)));
    }

    @Test
    void savePersistsValuesAndReportsCoverage() {
        Panel with = panel(1, 1);
        with.setLatitude(45.0);
        with.setLongitude(25.0);
        when(panels.findByFarmId(1L)).thenReturn(List.of(with, panel(1, 2)));

        GeoreferenceService.Georeference g = service.save(1L, body(45.0, 25.0, 90.0, 5.0, 3.0));

        assertEquals(90.0, farm.getGeoBearingDeg());
        assertEquals(1, g.panelsWithCoordinates());
        assertEquals(2, g.panelsTotal());
    }
}
