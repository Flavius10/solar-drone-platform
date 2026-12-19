package com.solar.backend.util;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class FlightPlannerTest {

    private FlightPlanner.Plan survey(java.util.List<Integer> focus) {
        return FlightPlanner.plan(45, 25, 0, 5, 3, 10, 20, focus, new FlightPlanner.Params());
    }

    private double dist(FlightPlanner.Waypoint a, FlightPlanner.Waypoint b) {
        return GeoUtil.haversineMeters(a.lat, a.lon, b.lat, b.lon);
    }

    @Test
    void footprintFollowsAltitudeAndFov() {
        assertEquals(2 * 30 * Math.tan(Math.toRadians(35)), survey(null).footprintM, 1e-6);
    }

    @Test
    void fullSurveyHasTwoWaypointsPerLaneAndAlternatingHeading() {
        FlightPlanner.Plan p = survey(null);
        assertEquals(p.lanes * 2, p.waypoints.size());
        assertEquals(0.0, p.waypoints.get(0).headingDeg, 1e-9);
        assertEquals(180.0, p.waypoints.get(2).headingDeg, 1e-9);
    }

    @Test
    void laneIsAsLongAsTheFarmPlusMargins() {
        FlightPlanner.Plan p = survey(null);
        assertEquals(19 * 3 + 6, dist(p.waypoints.get(0), p.waypoints.get(1)), 0.3);
    }

    @Test
    void focusRowsGetOneLaneEachAndAreDeduplicated() {
        FlightPlanner.Plan p = survey(Arrays.asList(7, 2, 2, 99));
        assertEquals(2, p.lanes);
        assertEquals(25.0, dist(p.waypoints.get(1), p.waypoints.get(2)), 0.3);
    }

    @Test
    void statisticsArePositive() {
        FlightPlanner.Plan p = survey(null);
        assertTrue(p.distanceM > 0);
        assertTrue(p.durationMin > 0);
        assertTrue(p.photos > p.lanes);
    }

    @Test
    void invalidParametersAreRejected() {
        FlightPlanner.Params high = new FlightPlanner.Params();
        high.altitudeM = 500;
        assertThrows(IllegalArgumentException.class, () -> FlightPlanner.plan(45, 25, 0, 5, 3, 10, 20, null, high));
        FlightPlanner.Params slow = new FlightPlanner.Params();
        slow.speedMs = 0;
        assertThrows(IllegalArgumentException.class, () -> FlightPlanner.plan(45, 25, 0, 5, 3, 10, 20, null, slow));
        assertThrows(IllegalArgumentException.class, () -> FlightPlanner.plan(45, 25, 0, 5, 3, 0, 20, null, new FlightPlanner.Params()));
    }

    @Test
    void bearingRotatesTheLanes() {
        FlightPlanner.Params p = new FlightPlanner.Params();
        FlightPlanner.Plan east = FlightPlanner.plan(45, 25, 90, 5, 3, 3, 10, null, p);
        assertEquals(90.0, east.waypoints.get(0).headingDeg, 1e-9);
        assertTrue(east.waypoints.get(1).lon > east.waypoints.get(0).lon);
    }
}
