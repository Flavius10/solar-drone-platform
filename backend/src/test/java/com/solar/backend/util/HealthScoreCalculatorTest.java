package com.solar.backend.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HealthScoreCalculatorTest {

    private HealthScoreCalculator.Result calc(int total, int defective, int fresh, double loss, double potential, int withOrder) {
        return HealthScoreCalculator.calculate(new HealthScoreCalculator.Input(total, defective, fresh, loss, potential, withOrder));
    }

    @Test
    void perfectFarmScores100() {
        HealthScoreCalculator.Result r = calc(100, 0, 100, 0, 1000, 0);
        assertEquals(100.0, r.score, 0.01);
        assertEquals("A", r.grade);
    }

    @Test
    void worstFarmScoresZero() {
        HealthScoreCalculator.Result r = calc(100, 40, 0, 300, 1000, 0);
        assertEquals(0.0, r.score, 0.01);
        assertEquals("E", r.grade);
    }

    @Test
    void mixedFarmIsWeighted() {
        // defects 75, loss 80, coverage 80, follow-up 50 -> 72.25
        HealthScoreCalculator.Result r = calc(100, 10, 80, 50, 1000, 5);
        assertEquals(72.25, r.score, 0.06);
        assertEquals("C", r.grade);
        assertEquals(4, r.components.size());
        assertEquals(100, r.components.stream().mapToInt(c -> c.weight).sum());
    }

    @Test
    void gradeBoundaries() {
        assertEquals("A", HealthScoreCalculator.grade(90));
        assertEquals("B", HealthScoreCalculator.grade(89.9));
        assertEquals("C", HealthScoreCalculator.grade(65));
        assertEquals("D", HealthScoreCalculator.grade(50));
        assertEquals("E", HealthScoreCalculator.grade(49.9));
    }

    @Test
    void uncoveredDefectsLowerOnlyTheFollowUpPart() {
        HealthScoreCalculator.Result withOrders = calc(100, 10, 100, 0, 1000, 10);
        HealthScoreCalculator.Result noOrders = calc(100, 10, 100, 0, 1000, 0);
        assertTrue(withOrders.score > noOrders.score);
    }

    @Test
    void emptyFarmDoesNotCrash() {
        assertEquals(4, calc(0, 0, 0, 0, 0, 0).components.size());
    }
}
