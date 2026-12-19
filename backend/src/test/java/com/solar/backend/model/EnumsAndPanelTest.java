package com.solar.backend.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EnumsAndPanelTest {

    @Test
    void defectTypeParsesCaseInsensitivelyAndFallsBackToNone() {
        assertEquals(DefectType.HOTSPOT, DefectType.fromString(" hotspot "));
        assertEquals(DefectType.NONE, DefectType.fromString("unknown"));
        assertEquals(DefectType.NONE, DefectType.fromString(null));
    }

    @Test
    void panelTierFallsBackToStandard() {
        assertEquals(PanelTier.PREMIUM, PanelTier.fromString("premium"));
        assertEquals(PanelTier.STANDARD, PanelTier.fromString("x"));
        assertEquals(PanelTier.STANDARD, PanelTier.fromString(null));
        assertTrue(PanelTier.BUDGET.getPricePerWatt() < PanelTier.PREMIUM.getPricePerWatt());
    }

    @Test
    void currencyFallsBackToUsd() {
        assertEquals(Currency.EUR, Currency.fromString("eur"));
        assertEquals(Currency.USD, Currency.fromString("nope"));
    }

    @Test
    void panelUsesOwnValuesThenFarmDefaultsThenHardDefaults() {
        Panel p = new Panel();
        assertEquals(400, p.getEffectiveWattage());
        assertEquals(PanelTier.STANDARD, p.getEffectiveTier());

        Farm farm = new Farm();
        farm.setDefaultWattage(550);
        farm.setDefaultTier(PanelTier.PREMIUM);
        p.setFarm(farm);
        assertEquals(550, p.getEffectiveWattage());
        assertEquals(PanelTier.PREMIUM, p.getEffectiveTier());

        p.setWattage(300);
        p.setTier(PanelTier.BUDGET);
        assertEquals(300, p.getEffectiveWattage());
        assertEquals(PanelTier.BUDGET, p.getEffectiveTier());
    }
}
