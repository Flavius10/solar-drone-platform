package com.solar.backend.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Farm health index, 0-100. Pure maths (no Spring) so it can be unit tested.
 * Four parts: how many panels are defective, how much energy is being lost,
 * how recently panels were inspected, and whether defects already have a work order.
 */
public final class HealthScoreCalculator {

    public static final int W_DEFECTS = 35;
    public static final int W_LOSS = 25;
    public static final int W_COVERAGE = 20;
    public static final int W_FOLLOW_UP = 20;

    private HealthScoreCalculator() {
    }

    public static final class Input {
        public int totalPanels;
        public int defectivePanels;
        public int freshlyInspectedPanels;
        public double monthlyLoss;
        public double potentialMonthly;
        public int defectsWithWorkOrder;

        public Input(int totalPanels, int defectivePanels, int freshlyInspectedPanels,
                     double monthlyLoss, double potentialMonthly, int defectsWithWorkOrder) {
            this.totalPanels = totalPanels;
            this.defectivePanels = defectivePanels;
            this.freshlyInspectedPanels = freshlyInspectedPanels;
            this.monthlyLoss = monthlyLoss;
            this.potentialMonthly = potentialMonthly;
            this.defectsWithWorkOrder = defectsWithWorkOrder;
        }
    }

    public static final class Component {
        public final String key;
        public final double score;
        public final int weight;

        public Component(String key, double score, int weight) {
            this.key = key;
            this.score = score;
            this.weight = weight;
        }
    }

    public static final class Result {
        public final double score;
        public final String grade;
        public final List<Component> components;

        public Result(double score, String grade, List<Component> components) {
            this.score = score;
            this.grade = grade;
            this.components = components;
        }
    }

    public static Result calculate(Input in) {
        List<Component> parts = new ArrayList<>();
        if (in.totalPanels <= 0) {
            parts.add(new Component("defects", 100, W_DEFECTS));
            parts.add(new Component("loss", 100, W_LOSS));
            parts.add(new Component("coverage", 0, W_COVERAGE));
            parts.add(new Component("followUp", 100, W_FOLLOW_UP));
            return new Result(round1(weighted(parts)), grade(weighted(parts)), parts);
        }

        double defectShare = clamp01((double) in.defectivePanels / in.totalPanels);
        double defects = 100 - 250 * defectShare;                       // 40% defective panels -> 0

        double lossShare = in.potentialMonthly > 0 ? clamp01(in.monthlyLoss / in.potentialMonthly) : 0;
        double loss = 100 - 400 * lossShare;                            // losing 25% of production -> 0

        double coverage = 100.0 * clamp01((double) in.freshlyInspectedPanels / in.totalPanels);

        double followUp = in.defectivePanels <= 0 ? 100
                : 100.0 * clamp01((double) in.defectsWithWorkOrder / in.defectivePanels);

        parts.add(new Component("defects", clampScore(defects), W_DEFECTS));
        parts.add(new Component("loss", clampScore(loss), W_LOSS));
        parts.add(new Component("coverage", clampScore(coverage), W_COVERAGE));
        parts.add(new Component("followUp", clampScore(followUp), W_FOLLOW_UP));

        double total = weighted(parts);
        return new Result(round1(total), grade(total), parts);
    }

    public static String grade(double score) {
        if (score >= 90) return "A";
        if (score >= 80) return "B";
        if (score >= 65) return "C";
        if (score >= 50) return "D";
        return "E";
    }

    private static double weighted(List<Component> parts) {
        double sum = 0;
        int weights = 0;
        for (Component c : parts) {
            sum += c.score * c.weight;
            weights += c.weight;
        }
        return weights == 0 ? 0 : sum / weights;
    }

    private static double clamp01(double v) {
        return Math.max(0, Math.min(1, v));
    }

    private static double clampScore(double v) {
        return round1(Math.max(0, Math.min(100, v)));
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
