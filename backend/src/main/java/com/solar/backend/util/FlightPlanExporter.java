package com.solar.backend.util;

import java.util.Locale;

/** Text exports of a {@link FlightPlanner.Plan}: KML (Google Earth / DJI Fly / Pilot), GeoJSON, Litchi CSV. */
public final class FlightPlanExporter {

    private FlightPlanExporter() {
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.7f", v);
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    public static String toKml(String name, FlightPlanner.Plan plan) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>\n");
        sb.append("<name>").append(escape(name)).append("</name>\n");
        sb.append("<Placemark><name>Path</name><Style><LineStyle><color>ff7a00e6</color><width>3</width></LineStyle></Style>");
        sb.append("<LineString><altitudeMode>relativeToGround</altitudeMode><coordinates>");
        for (FlightPlanner.Waypoint w : plan.waypoints) {
            sb.append(f(w.lon)).append(',').append(f(w.lat)).append(',').append(String.format(Locale.ROOT, "%.1f", w.altM)).append(' ');
        }
        sb.append("</coordinates></LineString></Placemark>\n");
        int i = 1;
        for (FlightPlanner.Waypoint w : plan.waypoints) {
            sb.append("<Placemark><name>WP").append(i++).append("</name><Point><altitudeMode>relativeToGround</altitudeMode><coordinates>")
              .append(f(w.lon)).append(',').append(f(w.lat)).append(',').append(String.format(Locale.ROOT, "%.1f", w.altM))
              .append("</coordinates></Point></Placemark>\n");
        }
        return sb.append("</Document></kml>\n").toString();
    }

    public static String toGeoJson(FlightPlanner.Plan plan) {
        StringBuilder sb = new StringBuilder("{\"type\":\"FeatureCollection\",\"features\":[");
        sb.append("{\"type\":\"Feature\",\"properties\":{\"kind\":\"path\"},\"geometry\":{\"type\":\"LineString\",\"coordinates\":[");
        boolean first = true;
        for (FlightPlanner.Waypoint w : plan.waypoints) {
            if (!first) sb.append(',');
            first = false;
            sb.append('[').append(f(w.lon)).append(',').append(f(w.lat)).append(',')
              .append(String.format(Locale.ROOT, "%.1f", w.altM)).append(']');
        }
        sb.append("]}}");
        int i = 1;
        for (FlightPlanner.Waypoint w : plan.waypoints) {
            sb.append(",{\"type\":\"Feature\",\"properties\":{\"kind\":\"waypoint\",\"index\":").append(i++)
              .append(",\"lane\":").append(w.lane).append(",\"heading\":").append(String.format(Locale.ROOT, "%.1f", w.headingDeg))
              .append("},\"geometry\":{\"type\":\"Point\",\"coordinates\":[").append(f(w.lon)).append(',').append(f(w.lat))
              .append(',').append(String.format(Locale.ROOT, "%.1f", w.altM)).append("]}}");
        }
        return sb.append("]}").toString();
    }

    /** Litchi mission CSV: nadir camera, constant speed, a photo every photoInterval meters. */
    public static String toLitchiCsv(FlightPlanner.Plan plan, double speedMs) {
        StringBuilder sb = new StringBuilder("latitude,longitude,altitude(m),heading(deg),curvesize(m),rotationdir,gimbalmode,gimbalpitchangle");
        for (int a = 1; a <= 15; a++) sb.append(",actiontype").append(a).append(",actionparam").append(a);
        sb.append(",altitudemode,speed(m/s),poi_latitude,poi_longitude,poi_altitude(m),poi_altitudemode,photo_distinterval\n");
        for (FlightPlanner.Waypoint w : plan.waypoints) {
            sb.append(f(w.lat)).append(',').append(f(w.lon)).append(',').append(String.format(Locale.ROOT, "%.1f", w.altM))
              .append(',').append(String.format(Locale.ROOT, "%.0f", w.headingDeg)).append(",0,0,2,-90");
            for (int a = 1; a <= 15; a++) sb.append(",-1,0");
            sb.append(",1,").append(String.format(Locale.ROOT, "%.1f", speedMs)).append(",0,0,0,0,")
              .append(String.format(Locale.ROOT, "%.1f", plan.photoIntervalM)).append('\n');
        }
        return sb.toString();
    }
}
