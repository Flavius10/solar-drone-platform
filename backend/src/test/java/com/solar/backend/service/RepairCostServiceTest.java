package com.solar.backend.service;

import com.solar.backend.model.Currency;
import com.solar.backend.model.Farm;
import com.solar.backend.model.Panel;
import com.solar.backend.model.PanelTier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RepairCostServiceTest {

    private RepairCostService service;
    private Panel panel; // 400 W, STANDARD (0.55 $/W) -> module 220 USD, labor 100 USD

    @BeforeEach
    void setUp() {
        service = new RepairCostService(CurrencyServiceTest.rates());
        panel = new Panel();
    }

    private double cost(String type, Double conf) {
        return service.estimateCost(type, conf, panel).amount();
    }

    @Test
    void highConfidenceCrackReplacesModule() {
        assertEquals(220 + 100 * 1.2, cost("CRACK", 0.9), 0.01);
    }

    @Test
    void lowConfidenceCrackInterpolatesRepairRange() {
        assertEquals(120 + (550 - 120) * 0.5, cost("CRACK", 0.5), 0.01);
    }

    @Test
    void hotspotAndPidThresholds() {
        assertEquals(220 * 0.5 + 100, cost("HOTSPOT", 0.95), 0.01);
        assertEquals(100 + (300 - 100) * 0.5, cost("HOTSPOT", 0.5), 0.01);
        assertEquals(220 + 100, cost("PID_EFFECT", 0.85), 0.01);
        assertEquals(100 + 100 / 2.0, cost("PID_EFFECT", 0.5), 0.01);
    }

    @Test
    void diodeUsesElectricalRangeAndDefaultConfidence() {
        assertEquals(300.0, cost("DIODE_FAILURE", 1.0), 0.01);
        assertEquals(100 + 200 * 0.7, cost("DIODE_FAILURE", null), 0.01);
    }

    @Test
    void confidenceIsClamped() {
        assertEquals(300.0, cost("DIODE_FAILURE", 5.0), 0.01);
        assertEquals(100.0, cost("DIODE_FAILURE", -2.0), 0.01);
    }

    @Test
    void cleaningAndNone() {
        assertEquals(10.0, cost("SOILING_LIGHT", 0.9), 0.01);
        assertEquals(15.0, cost("SOILING_MODERATE", 0.9), 0.01);
        assertEquals(20.0, cost("SOILING_HEAVY", 0.9), 0.01);
        assertEquals(22.0, cost("BIRD_DROPPINGS", 0.9), 0.01);
        assertEquals(50.0, cost("OBSTRUCTION", 0.9), 0.01);
        assertEquals(0.0, cost("NONE", 0.9), 0.0);
        assertEquals(0.0, cost("garbage", 0.9), 0.0);
    }

    @Test
    void farmCurrencyAndLaborRateAreUsed() {
        Farm farm = new Farm();
        farm.setCurrency(Currency.EUR);
        farm.setLaborRatePerHour(200.0);
        panel.setFarm(farm);
        assertEquals(100.0, cost("OBSTRUCTION", 0.9), 0.01);   // 200 * 0.5
        assertEquals(8.6, cost("SOILING_LIGHT", 0.9), 0.01);   // 10 USD in EUR
        assertEquals(Currency.EUR, service.estimateCost("CRACK", 0.5, panel).currency());
    }

    @Test
    void premiumHighWattagePanelCostsMore() {
        panel.setWattage(500);
        panel.setTier(PanelTier.PREMIUM);
        assertEquals(500 * 0.95 + 120, cost("CRACK", 0.9), 0.01);
    }

    @Test
    void nullPanelUsesDefaults() {
        assertEquals(340.0, service.estimateCost("CRACK", 0.9, null).amount(), 0.01);
    }
}
