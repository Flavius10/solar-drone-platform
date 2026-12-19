package com.solar.backend.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class YoloLabelUtilTest {

    private static final List<String> CLASSES = List.of("CRACK", "HOTSPOT", "DIODE_FAILURE");

    @Test
    void correctKeepsDetectedClassAndNormalizes() {
        List<String> l = YoloLabelUtil.labelLines("100,100,300,200,0.9", 400, 400, "HOTSPOT", "CORRECT", null, CLASSES);
        assertEquals(1, l.size());
        assertEquals("1 0.500000 0.375000 0.500000 0.250000", l.get(0));
    }

    @Test
    void wrongWithNewTypeRelabels() {
        List<String> l = YoloLabelUtil.labelLines("0,0,200,200,0.5", 400, 400, "HOTSPOT", "WRONG", "CRACK", CLASSES);
        assertTrue(l.get(0).startsWith("0 "));
    }

    @Test
    void wrongNoneIsNegativeImage() {
        List<String> l = YoloLabelUtil.labelLines("0,0,200,200,0.5", 400, 400, "HOTSPOT", "WRONG", "NONE", CLASSES);
        assertNotNull(l);
        assertTrue(l.isEmpty());
    }

    @Test
    void unusableCasesReturnNull() {
        assertNull(YoloLabelUtil.labelLines(null, 400, 400, "HOTSPOT", "CORRECT", null, CLASSES));
        assertNull(YoloLabelUtil.labelLines("0,0,10,10,1", 400, 400, "SOILING_HEAVY", "CORRECT", null, CLASSES));
        assertNull(YoloLabelUtil.labelLines("0,0,10,10,1", 0, 400, "HOTSPOT", "CORRECT", null, CLASSES));
    }

    @Test
    void clampsBoxesOutsideImage() {
        List<String> l = YoloLabelUtil.labelLines("-50,-50,100,100,0.8", 200, 200, "CRACK", "CORRECT", null, CLASSES);
        assertEquals("0 0.250000 0.250000 0.500000 0.500000", l.get(0));
    }
}
