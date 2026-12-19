package com.solar.backend.service;

import com.solar.backend.model.DefectType;
import com.solar.backend.model.Farm;
import com.solar.backend.model.Panel;
import com.solar.backend.repository.InspectionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ProductionLossServiceTest {

    private ProductionLossService service;

    @BeforeEach
    void setUp() {
        service = new ProductionLossService(mock(InspectionRepository.class), CurrencyServiceTest.rates(),
                mock(FarmAccessService.class), mock(QuoteService.class));
    }

    @Test
    void lossFractionsAreOrderedSensibly() {
        assertEquals(0.0, service.lossFraction(DefectType.NONE));
        assertTrue(service.lossFraction(DefectType.DIODE_FAILURE) > service.lossFraction(DefectType.CRACK));
        assertTrue(service.lossFraction(DefectType.SOILING_HEAVY) > service.lossFraction(DefectType.SOILING_LIGHT));
    }

    @Test
    void estimateWithDefaults() {
        Panel p = new Panel(); // 400 W, 3.5 sun hours, 0.15 USD/kWh
        ProductionLossService.LossEstimate e = service.estimate(DefectType.HOTSPOT, p, 100.0);
        assertEquals(0.4 * 3.5 * 30 * 0.8 * 0.20, e.monthlyKwh(), 0.01);
        assertEquals(1.01, e.monthlyMoney(), 0.01);
        assertEquals(2976.2, e.paybackDays(), 0.1);
    }

    @Test
    void estimateUsesFarmSettings() {
        Farm farm = new Farm();
        farm.setPeakSunHours(5.0);
        farm.setEnergyPricePerKwh(0.30);
        Panel p = new Panel();
        p.setFarm(farm);
        p.setWattage(500);
        ProductionLossService.LossEstimate e = service.estimate(DefectType.CRACK, p, 0);
        assertEquals(9.0, e.monthlyKwh(), 0.01);
        assertEquals(2.7, e.monthlyMoney(), 0.01);
        assertEquals(0.0, e.paybackDays(), 0.01);
    }

    @Test
    void noDefectMeansNoLossAndNoPayback() {
        ProductionLossService.LossEstimate e = service.estimate(DefectType.NONE, new Panel(), 50);
        assertEquals(0.0, e.monthlyKwh());
        assertNull(e.paybackDays());
    }
}
