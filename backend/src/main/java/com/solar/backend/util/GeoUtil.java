package com.solar.backend.util;

import java.util.List;

/**
 * Pure geo helpers (no Spring) so they can be unit tested in isolation.
 */
public final class GeoUtil {

    private static final double EARTH_RADIUS_M = 6371000.0;
    private static final double METERS_PER_DEG_LAT = 111320.0;

    private GeoUtil() {
    }

    public static final class LatLon {
        public final double lat;
        public final double lon;

        public LatLon(double lat, double lon) {
            this.lat = lat;
            this.lon = lon;
        }
    }

    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /**
     * Position of a panel in a regular grid. Origin = panel (row 1, col 1).
     * Columns run along the bearing (degrees clockwise from north), rows run 90 degrees clockwise from that.
     */
    public static LatLon gridToLatLon(double originLat, double originLon, double bearingDeg,
                                      double rowSpacingM, double colSpacingM, int row, int col) {
        return offsetToLatLon(originLat, originLon, bearingDeg, (col - 1) * colSpacingM, (row - 1) * rowSpacingM);
    }

    /**
     * Point at alongColM meters from the origin in the column direction (bearing) and alongRowM meters
     * in the row direction (bearing + 90 degrees).
     */
    public static LatLon offsetToLatLon(double originLat, double originLon, double bearingDeg,
                                        double alongColM, double alongRowM) {
        double b = Math.toRadians(bearingDeg);
        double colN = Math.cos(b), colE = Math.sin(b);
        double rowN = -Math.sin(b), rowE = Math.cos(b);
        double north = alongColM * colN + alongRowM * rowN;
        double east = alongColM * colE + alongRowM * rowE;
        double lat = originLat + north / METERS_PER_DEG_LAT;
        double lon = originLon + east / (METERS_PER_DEG_LAT * Math.cos(Math.toRadians(originLat)));
        return new LatLon(lat, lon);
    }

    /**
     * Index of the closest point within maxMeters, or -1 if none is close enough.
     * Points with NaN coordinates are skipped.
     */
    public static int nearestIndex(double lat, double lon, List<LatLon> points, double maxMeters) {
        int best = -1;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < points.size(); i++) {
            LatLon p = points.get(i);
            if (p == null || Double.isNaN(p.lat) || Double.isNaN(p.lon)) continue;
            double d = haversineMeters(lat, lon, p.lat, p.lon);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return (best >= 0 && bestDist <= maxMeters) ? best : -1;
    }
}
