package com.solar.backend;

import com.solar.backend.model.dto.VideoPrepOptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VideoPrepOptionsTest {

    @Test
    void emptyOptionsAreValidAndEmpty() {
        VideoPrepOptions o = new VideoPrepOptions(null, null, null, null, null, null);
        assertTrue(o.isEmpty());
        assertDoesNotThrow(o::validate);
    }

    @Test
    void endBeforeStartIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new VideoPrepOptions(10.0, 5.0, null, null, null, null).validate());
    }

    @Test
    void partialCropIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new VideoPrepOptions(null, null, 0.1, 0.1, null, null).validate());
    }
}
