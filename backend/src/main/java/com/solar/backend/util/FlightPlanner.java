package com.solar.backend.util;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Builds a "lawnmower" survey path over a georeferenced panel grid (pure maths, no Spring).
 * Lanes run along the panel columns; consecutive lanes are flown in opposite directions.
 */
public final class FlightPlanner {

    private FlightPlanner() {
    }

    public static final class Params {
        public double altitudeM = 30;
        public double sideOverlap = 0.7;   // between lanes
        public double frontOverlap = 0.8;  // between photos along a lane
        public double fovDeg = 70;         // horizontal field of view of the camera
        public double speedMs = 5;
        public double marginM = 3;         // fly a bit beyond the first/last column
    }

    public static final class Waypoint {
        public final double lat;
        public final double lon;
        public final double altM;
        public final double headingDeg;
        public final int lane;

        Waypoint(double lat, double lon, double altM, double headingDeg, int lane) {
            this.lat = lat;
            this.lon = lon;
            this.altM = altM;
            this.headingDeg = headingDeg;
            this.lane = lane;
        }
    }

    public static final class Plan {
        public final List<Waypoint> waypoints = new ArrayList<>();
        public int lanes;
        public double distanceM;
        public double durationMin;
        public int photos;
        public double footprintM;
        public double laneSpacingM;
        public double photoIntervalM;
    }

    /**
     * @param focusRows 1-based panel rows to fly over (one lane each); null = survey the whole farm
     */
    public static Plan plan(double originLat, double originLon, double bearingDeg,
                            double rowSpacingM, double colSpacingM, int rows, int cols,
                            List<Integer> focusRows, Params p) {
        if (rows < 1 || cols < 1) throw new IllegalArgumentException("The farm has no panels.");
        if (p.altitudeM < 5 || p.altitudeM > 120) throw new IllegalArgumentException("Altitude must be between 5 and 120 m.");
        if (p.speedMs <= 0) throw new IllegalArgumentException("Speed must be positive.");
        if (p.sideOverlap < 0 || p.sideOverlap > 0.95 || p.frontOverlap < 0 || p.frontOverlap > 0.95) {
            throw new IllegalArgumentException("Overlap must be between 0 and 0.95.");
        }
        if (p.fovDeg < 20 || p.fovDeg > 140) throw new IllegalArgumentException("Field of view must be between 20 and 140 degrees.");

        Plan plan = new Plan();
        plan.footprintM = 2 * p.altitudeM * Math.tan(Math.toRadians(p.fovDeg / 2));
        double alongFootprint = plan.footprintM * 0.75;               // 4:3 sensor, short side along the flight
        plan.photoIntervalM = Math.max(1.0, alongFootprint * (1 - p.frontOverlap));

        double extentX = (cols - 1) * colSpacingM;
        double x0 = -p.marginM;
        double x1 = extentX + p.marginM;
        double extentY = (rows - 1) * rowSpacingM;

        List<Double> laneY = new ArrayList<>();
        if (focusRows != null && !focusRows.isEmpty()) {
            for (Integer r : new TreeSet<>(focusRows)) {
                if (r >= 1 && r <= rows) laneY.add((r - 1) * rowSpacingM);
            }
            plan.laneSpacingM = rowSpacingM;
        } else {
            double spacing = Math.max(0.5, plan.footprintM * (1 - p.sideOverlap));
            plan.laneSpacingM = spacing;
            int n = extentY <= 0 ? 1 : (int) Math.ceil(extentY / spacing) + 1;
            for (int i = 0; i < n; i++) laneY.add(Math.min(i * spacing, extentY));
        }
        if (laneY.isEmpty()) throw new IllegalArgumentException("No rows to fly over.");

        double[] last = null;
        boolean forward = true;
        for (int i = 0; i < laneY.size(); i++) {
            double y = laneY.get(i);
            double xa = forward ? x0 : x1;
            double xb = forward ? x1 : x0;
            double heading = normalize(forward ? bearingDeg : bearingDeg + 180);
            addWaypoint(plan, originLat, originLon, bearingDeg, xa, y, p.altitudeM, heading, i + 1, last);
            last = new double[]{xa, y};
            addWaypoint(plan, originLat, originLon, bearingDeg, xb, y, p.altitudeM, heading, i + 1, last);
            last = new double[]{xb, y};
            plan.photos += (int) Math.ceil(Math.abs(xb - xa) / plan.photoIntervalM) + 1;
            forward = !forward;
        }
        plan.lanes = laneY.size();
        plan.durationMin = Math.round(plan.distanceM / p.speedMs / 6.0) / 10.0;   // minutes, 1 decimal
        plan.distanceM = Math.round(plan.distanceM * 10.0) / 10.0;
        return plan;
    }

    private static void addWaypoint(Plan plan, double lat, double lon, double bearing, double x, double y,
                                    double alt, double heading, int lane, double[] previous) {
        GeoUtil.LatLon ll = GeoUtil.offsetToLatLon(lat, lon, bearing, x, y);
        plan.waypoints.add(new Waypoint(ll.lat, ll.lon, alt, heading, lane));
        if (previous != null) {
            plan.distanceM += Math.hypot(x - previous[0], y - previous[1]);
        }
    }

    private static double normalize(double deg) {
        double d = deg % 360;
        return d < 0 ? d + 360 : d;
    }
}
