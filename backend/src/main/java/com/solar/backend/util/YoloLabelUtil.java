package com.solar.backend.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds YOLO label lines from stored detection boxes ("x1,y1,x2,y2,conf;..." in pixels) and user feedback.
 */
public final class YoloLabelUtil {

    private YoloLabelUtil() {
    }

    /**
     * @return label lines (possibly empty = negative image), or null when the image cannot be used.
     */
    public static List<String> labelLines(String boxes, int imgW, int imgH, String detectedType,
                                          String feedbackStatus, String correctedType, List<String> classNames) {
        if (imgW <= 0 || imgH <= 0 || feedbackStatus == null) return null;
        String status = feedbackStatus.trim().toUpperCase();
        List<String> lines = new ArrayList<>();

        String cls;
        if (status.equals("CORRECT")) {
            cls = detectedType;
        } else if (status.equals("WRONG")) {
            if (correctedType == null) return null;
            if (correctedType.equalsIgnoreCase("NONE")) return lines; // false positive -> negative image
            cls = correctedType;
        } else {
            return null;
        }
        if (cls == null) return null;
        int classId = classNames.indexOf(cls.toUpperCase());
        if (classId < 0) return null;
        if (boxes == null || boxes.isBlank()) return null; // no location known

        for (String box : boxes.split(";")) {
            String[] p = box.trim().split(",");
            if (p.length < 4) continue;
            try {
                double x1 = clamp(Double.parseDouble(p[0]), 0, imgW);
                double y1 = clamp(Double.parseDouble(p[1]), 0, imgH);
                double x2 = clamp(Double.parseDouble(p[2]), 0, imgW);
                double y2 = clamp(Double.parseDouble(p[3]), 0, imgH);
                double w = x2 - x1, h = y2 - y1;
                if (w <= 1 || h <= 1) continue;
                lines.add(String.format(Locale.ROOT, "%d %.6f %.6f %.6f %.6f",
                        classId, (x1 + w / 2) / imgW, (y1 + h / 2) / imgH, w / imgW, h / imgH));
            } catch (NumberFormatException ignored) {
                // skip malformed box
            }
        }
        return lines.isEmpty() ? null : lines;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
