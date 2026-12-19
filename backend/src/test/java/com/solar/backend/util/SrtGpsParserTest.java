package com.solar.backend.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SrtGpsParserTest {

    private static final String SRT = "1\n00:00:00,000 --> 00:00:00,033\n[iso : 100] [latitude: 45.000000] [longitude: 25.000000] [rel_alt: 30]\n\n"
            + "2\n00:00:01,000 --> 00:00:01,033\n[latitude : 45.000090] [longitude : 25.000000]\n\n"
            + "3\n00:00:02,000 --> 00:00:02,033\nGPS (25.0, 45.00018, 30)\n\n"
            + "4\n00:00:03,000 --> 00:00:03,033\n[latitude: 0.0] [longitude: 0.0]\n";

    @Test
    void parsesBothFormatsAndSkipsNoFix() {
        List<SrtGpsParser.GpsPoint> p = SrtGpsParser.parse(SRT);
        assertEquals(3, p.size());
        assertEquals(2.0, p.get(2).t, 1e-6);
        assertEquals(45.00018, p.get(2).lat, 1e-9);
    }

    @Test
    void interpolatesAndClamps() {
        List<SrtGpsParser.GpsPoint> p = SrtGpsParser.parse(SRT);
        assertEquals(45.000045, SrtGpsParser.positionAt(p, 0.5).lat, 1e-7);
        assertEquals(45.0, SrtGpsParser.positionAt(p, -5).lat, 1e-9);
        assertEquals(45.00018, SrtGpsParser.positionAt(p, 99).lat, 1e-9);
    }

    @Test
    void emptyInput() {
        assertTrue(SrtGpsParser.parse("").isEmpty());
        assertNull(SrtGpsParser.positionAt(List.of(), 1));
    }
}
