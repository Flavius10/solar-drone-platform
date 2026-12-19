package com.solar.backend.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CsvLineUtilTest {

    @Test
    void splitsOnCommas() {
        assertArrayEquals(new String[]{"1", "2", "A1", "450", "STANDARD"}, CsvLineUtil.split("1,2,A1,450,STANDARD"));
    }

    @Test
    void splitsOnSemicolonsWhenThereAreNoCommas() {
        assertArrayEquals(new String[]{"1", "2", "A1", "450", "STANDARD"}, CsvLineUtil.split("1;2;A1;450;STANDARD"));
    }

    @Test
    void keepsEmptyOptionalCells() {
        assertArrayEquals(new String[]{"1", "3", "", "", ""}, CsvLineUtil.split("1,3,,,"));
        assertArrayEquals(new String[]{"1", "3", "", "", ""}, CsvLineUtil.split("1;3;;;"));
    }

    @Test
    void commaWinsWhenBothAppear() {
        assertArrayEquals(new String[]{"1", "2;x"}, CsvLineUtil.split("1,2;x"));
    }

    @Test
    void stripsBom() {
        assertEquals("row,column", CsvLineUtil.stripBom("﻿row,column"));
        assertEquals("row,column", CsvLineUtil.stripBom("row,column"));
    }
}
