package com.solar.backend.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DegradationForecasterTest {

    private DegradationForecaster.Point p(int daysAgo, double v) {
        return new DegradationForecaster.Point(LocalDate.now().minusDays(daysAgo), v);
    }

    @Test
    void risingSeriesIsWorseningAndProjectsForward() {
        DegradationForecaster.Result r = DegradationForecaster.analyze(
                Arrays.asList(p(90, 0.0), p(60, 0.1), p(30, 0.2), p(0, 0.3)), 90);
        assertEquals("WORSENING", r.trend);
        assertEquals(0.1, r.slopePer30Days, 1e-9);
        assertEquals(0.6, r.projected, 1e-9);
        assertEquals(0.3, r.current, 1e-9);
    }

    @Test
    void flatSeriesIsStable() {
        DegradationForecaster.Result r = DegradationForecaster.analyze(
                Arrays.asList(p(90, 0.2), p(60, 0.2), p(30, 0.2), p(0, 0.2)), 90);
        assertEquals("STABLE", r.trend);
        assertEquals(0.2, r.projected, 1e-9);
    }

    @Test
    void fallingSeriesIsImprovingAndNeverGoesBelowZero() {
        DegradationForecaster.Result r = DegradationForecaster.analyze(
                Arrays.asList(p(90, 0.5), p(60, 0.3), p(30, 0.1), p(0, 0.0)), 90);
        assertEquals("IMPROVING", r.trend);
        assertEquals(0.0, r.projected, 1e-9);
    }

    @Test
    void projectionNeverExceedsOne() {
        DegradationForecaster.Result r = DegradationForecaster.analyze(
                Arrays.asList(p(0, 0.9), p(30, 0.5), p(90, 0.0), p(60, 0.2)), 90);   // unsorted on purpose
        assertEquals("WORSENING", r.trend);
        assertEquals(1.0, r.projected, 1e-9);
    }

    @Test
    void tooLittleDataKeepsTheLastValue() {
        DegradationForecaster.Result few = DegradationForecaster.analyze(Arrays.asList(p(5, 0.2), p(0, 0.9)), 90);
        assertEquals("INSUFFICIENT_DATA", few.trend);
        assertEquals(0.9, few.projected, 1e-9);

        DegradationForecaster.Result shortSpan = DegradationForecaster.analyze(
                Arrays.asList(p(6, 0.0), p(3, 0.1), p(0, 0.3)), 90);
        assertEquals("INSUFFICIENT_DATA", shortSpan.trend);

        assertEquals("INSUFFICIENT_DATA", DegradationForecaster.analyze(List.of(), 90).trend);
    }

    @Test
    void projectContinuesTheLine() {
        double[] next = DegradationForecaster.project(new double[]{0.1, 0.2, 0.3}, 3);
        assertEquals(0.4, next[0], 1e-9);
        assertEquals(0.6, next[2], 1e-9);
        assertEquals(0.4, DegradationForecaster.project(new double[]{0.4}, 2)[1], 1e-9);
        assertEquals(0.0, DegradationForecaster.project(new double[]{}, 2)[0], 1e-9);
    }
}
