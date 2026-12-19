package com.solar.backend.util;

import java.util.regex.Pattern;

/** Small helpers for CSV files saved by Excel: it uses ';' in many locales (e.g. Romanian) and may add a BOM. */
public final class CsvLineUtil {

    private CsvLineUtil() {}

    public static String stripBom(String line) {
        return line != null && line.startsWith("﻿") ? line.substring(1) : line;
    }

    /** Splits on ',' or, when the line has ';' and no ',', on ';'. Trailing empty cells are kept. */
    public static String[] split(String line) {
        char separator = (line.indexOf(';') >= 0 && line.indexOf(',') < 0) ? ';' : ',';
        return line.split(Pattern.quote(String.valueOf(separator)), -1);
    }
}
