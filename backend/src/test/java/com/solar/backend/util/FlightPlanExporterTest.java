package com.solar.backend.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FlightPlanExporterTest {

    private final FlightPlanner.Plan plan = FlightPlanner.plan(45, 25, 0, 5, 3, 10, 20, List.of(2, 7), new FlightPlanner.Params());

    @Test
    void kmlEscapesTheNameAndContainsPathAndWaypoints() {
        String kml = FlightPlanExporter.toKml("A & B <farm>", plan);
        assertTrue(kml.contains("A &amp; B &lt;farm&gt;"));
        assertTrue(kml.contains("<LineString>"));
        assertEquals(plan.waypoints.size() + 1, kml.split("<Placemark>", -1).length - 1);
    }

    @Test
    void geoJsonHasPathAndOnePointPerWaypoint() {
        String json = FlightPlanExporter.toGeoJson(plan);
        assertTrue(json.startsWith("{\"type\":\"FeatureCollection\""));
        assertTrue(json.contains("\"kind\":\"path\""));
        assertEquals(plan.waypoints.size(), json.split("\"kind\":\"waypoint\"", -1).length - 1);
    }

    @Test
    void litchiCsvHasConsistentColumns() {
        String[] lines = FlightPlanExporter.toLitchiCsv(plan, 5).split("\n");
        assertEquals(plan.waypoints.size() + 1, lines.length);
        assertTrue(lines[0].startsWith("latitude,longitude,altitude(m)"));
        int columns = lines[0].split(",").length;
        for (String l : lines) assertEquals(columns, l.split(",").length);
    }
}
