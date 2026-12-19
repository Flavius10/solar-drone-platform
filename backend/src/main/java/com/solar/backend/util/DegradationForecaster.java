package com.solar.backend.util;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Straight-line trend and projection over a short time series (pure maths, no Spring).
 * With a few inspections per panel this is deliberately simple: a least-squares line, clamped to 0..1.
 */
public final class DegradationForecaster {

    public static final int MIN_POINTS = 3;
    public static final int MIN_SPAN_DAYS = 14;
    /** A change of more than 2 percentage points of severity per 30 days counts as a trend. */
    public static final double TREND_THRESHOLD_PER_30_DAYS = 0.02;

    private DegradationForecaster() {
    }

    public static final class Point {
        public final LocalDate date;
        public final double value;

        public Point(LocalDate date, double value) {
            this.date = date;
            this.value = value;
        }
    }

    public static final class Result {
        public final int points;
        public final double current;           // last observed value
        public final double projected;         // value at the end of the horizon, clamped to 0..1
        public final double slopePer30Days;
        public final String trend;             // WORSENING, STABLE, IMPROVING, INSUFFICIENT_DATA

        Result(int points, double current, double projected, double slopePer30Days, String trend) {
            this.points = points;
            this.current = current;
            this.projected = projected;
            this.slopePer30Days = slopePer30Days;
            this.trend = trend;
        }
    }

    public static Result analyze(List<Point> input, int horizonDays) {
        List<Point> pts = new ArrayList<>(input);
        pts.sort((a, b) -> a.date.compareTo(b.date));
        if (pts.isEmpty()) return new Result(0, 0, 0, 0, "INSUFFICIENT_DATA");

        Point last = pts.get(pts.size() - 1);
        long span = ChronoUnit.DAYS.between(pts.get(0).date, last.date);
        if (pts.size() < MIN_POINTS || span < MIN_SPAN_DAYS) {
            return new Result(pts.size(), last.value, last.value, 0, "INSUFFICIENT_DATA");
        }

        LocalDate t0 = pts.get(0).date;
        int n = pts.size();
        double sx = 0, sy = 0, sxx = 0, sxy = 0;
        for (Point p : pts) {
            double x = ChronoUnit.DAYS.between(t0, p.date);
            sx += x;
            sy += p.value;
            sxx += x * x;
            sxy += x * p.value;
        }
        double denom = n * sxx - sx * sx;
        double slope = denom == 0 ? 0 : (n * sxy - sx * sy) / denom;     // per day
        double intercept = (sy - slope * sx) / n;

        double xLast = span;
        double fittedNow = intercept + slope * xLast;
        double projected = clamp01(fittedNow + slope * horizonDays);
        double per30 = slope * 30;
        String trend = per30 > TREND_THRESHOLD_PER_30_DAYS ? "WORSENING"
                : per30 < -TREND_THRESHOLD_PER_30_DAYS ? "IMPROVING" : "STABLE";
        return new Result(n, last.value, projected, per30, trend);
    }

    /** Next values of a series sampled at equal steps (e.g. months), as a clamped least-squares line. */
    public static double[] project(double[] values, int steps) {
        int n = values.length;
        double[] out = new double[steps];
        if (n == 0) return out;
        if (n == 1) {
            java.util.Arrays.fill(out, clamp01(values[0]));
            return out;
        }
        double sx = 0, sy = 0, sxx = 0, sxy = 0;
        for (int i = 0; i < n; i++) {
            sx += i;
            sy += values[i];
            sxx += (double) i * i;
            sxy += i * values[i];
        }
        double denom = n * sxx - sx * sx;
        double slope = denom == 0 ? 0 : (n * sxy - sx * sy) / denom;
        double intercept = (sy - slope * sx) / n;
        for (int k = 0; k < steps; k++) {
            out[k] = clamp01(intercept + slope * (n + k));
        }
        return out;
    }

    private static double clamp01(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
