package com.solar.backend.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses DJI .SRT telemetry sidecars into time-stamped GPS points and interpolates between them.
 * Supported: "[latitude: x] [longitude: y]" (also "latitude : x") and "GPS (lon, lat, alt)".
 */
public final class SrtGpsParser {

    private static final Pattern TIME = Pattern.compile(
            "(\\d{1,2}):(\\d{2}):(\\d{2})[,.](\\d{1,3})\\s*-->");
    private static final Pattern LAT = Pattern.compile("latitude\\s*:\\s*(-?\\d+(?:\\.\\d+)?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern LON = Pattern.compile("longitud?e?\\s*:\\s*(-?\\d+(?:\\.\\d+)?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern GPS = Pattern.compile("GPS\\s*\\(\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)");

    private SrtGpsParser() {
    }

    public static final class GpsPoint {
        public final double t;
        public final double lat;
        public final double lon;

        public GpsPoint(double t, double lat, double lon) {
            this.t = t;
            this.lat = lat;
            this.lon = lon;
        }
    }

    public static List<GpsPoint> parse(String srt) {
        List<GpsPoint> out = new ArrayList<>();
        if (srt == null || srt.isBlank()) return out;
        String[] blocks = srt.replace("\r", "").split("\\n\\s*\\n");
        for (String block : blocks) {
            Matcher tm = TIME.matcher(block);
            if (!tm.find()) continue;
            double t = Integer.parseInt(tm.group(1)) * 3600.0 + Integer.parseInt(tm.group(2)) * 60.0
                    + Integer.parseInt(tm.group(3)) + Double.parseDouble("0." + tm.group(4));
            Double lat = null, lon = null;
            Matcher lm = LAT.matcher(block);
            Matcher om = LON.matcher(block);
            if (lm.find() && om.find()) {
                lat = Double.parseDouble(lm.group(1));
                lon = Double.parseDouble(om.group(1));
            } else {
                Matcher gm = GPS.matcher(block);
                if (gm.find()) {
                    lon = Double.parseDouble(gm.group(1));
                    lat = Double.parseDouble(gm.group(2));
                }
            }
            if (lat == null || lon == null) continue;
            if (Math.abs(lat) > 90 || Math.abs(lon) > 180) continue;
            if (lat == 0.0 && lon == 0.0) continue; // no GPS fix
            out.add(new GpsPoint(t, lat, lon));
        }
        return out;
    }

    /** Linear interpolation at time t (clamped to the first/last point). Null if no points. */
    public static GeoUtil.LatLon positionAt(List<GpsPoint> points, double t) {
        if (points == null || points.isEmpty()) return null;
        if (t <= points.get(0).t) return new GeoUtil.LatLon(points.get(0).lat, points.get(0).lon);
        GpsPoint last = points.get(points.size() - 1);
        if (t >= last.t) return new GeoUtil.LatLon(last.lat, last.lon);
        for (int i = 1; i < points.size(); i++) {
            GpsPoint b = points.get(i);
            if (t <= b.t) {
                GpsPoint a = points.get(i - 1);
                double span = b.t - a.t;
                double f = span <= 0 ? 0 : (t - a.t) / span;
                return new GeoUtil.LatLon(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f);
            }
        }
        return new GeoUtil.LatLon(last.lat, last.lon);
    }
}
