package com.solar.backend.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GeoUtilTest {

    @Test
    void haversineTenMeters() {
        assertEquals(10.0, GeoUtil.haversineMeters(45, 25, 45.00009, 25), 0.1);
    }

    @Test
    void gridDistanceMatchesSpacing() {
        GeoUtil.LatLon g = GeoUtil.gridToLatLon(45, 25, 0, 5, 3, 2, 2);
        assertEquals(Math.hypot(5, 3), GeoUtil.haversineMeters(45, 25, g.lat, g.lon), 0.1);
    }

    @Test
    void nearestIndexFindsPanelOrNone() {
        List<GeoUtil.LatLon> pts = new ArrayList<>();
        for (int r = 1; r <= 3; r++) for (int c = 1; c <= 3; c++) pts.add(GeoUtil.gridToLatLon(45, 25, 30, 5, 3, r, c));
        GeoUtil.LatLon target = GeoUtil.gridToLatLon(45, 25, 30, 5, 3, 2, 3);
        assertEquals(5, GeoUtil.nearestIndex(target.lat + 0.000005, target.lon, pts, 15));
        assertEquals(-1, GeoUtil.nearestIndex(46, 26, pts, 15));
    }

    @Test
    void nearestIndexSkipsNullPoints() {
        List<GeoUtil.LatLon> pts = new ArrayList<>();
        pts.add(null);
        pts.add(new GeoUtil.LatLon(45, 25));
        assertEquals(1, GeoUtil.nearestIndex(45, 25, pts, 5));
    }
}
