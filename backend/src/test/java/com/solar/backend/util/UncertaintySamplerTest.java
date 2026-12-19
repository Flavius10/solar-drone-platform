package com.solar.backend.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UncertaintySamplerTest {

    @Test
    void scorePeaksAtTheCentreAndFallsOffBothWays() {
        assertEquals(1.0, UncertaintySampler.score(UncertaintySampler.CENTER), 1e-9);
        assertEquals(0.0, UncertaintySampler.score(0.0), 1e-9);
        assertEquals(0.0, UncertaintySampler.score(1.0), 1e-9);
        assertTrue(UncertaintySampler.score(0.5) > UncertaintySampler.score(0.9));
        assertTrue(UncertaintySampler.score(0.6) > UncertaintySampler.score(0.99));
    }

    @Test
    void unknownConfidenceGetsMediumPriorityAndOutOfRangeIsClamped() {
        assertEquals(0.5, UncertaintySampler.score(null), 1e-9);
        assertEquals(0.0, UncertaintySampler.score(5.0), 1e-9);
        assertEquals(0.0, UncertaintySampler.score(-3.0), 1e-9);
    }

    @Test
    void precisionIsAPercentageOrNull() {
        assertEquals(75.0, UncertaintySampler.precision(3, 1));
        assertEquals(100.0, UncertaintySampler.precision(4, 0));
        assertNull(UncertaintySampler.precision(0, 0));
    }
}
