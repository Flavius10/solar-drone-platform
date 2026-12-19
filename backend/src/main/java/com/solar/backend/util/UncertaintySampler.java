package com.solar.backend.util;

/**
 * Active learning helper: which detections are most worth a human look.
 * A detector is least sure around the middle of its confidence range, so those are labelled first;
 * their corrections teach the model the most.
 */
public final class UncertaintySampler {

    /** Confidence at which the detector is assumed to be "most confused". */
    public static final double CENTER = 0.55;

    private UncertaintySampler() {
    }

    /** 1.0 = most uncertain (confidence at the centre), 0.0 = very sure or very unsure. */
    public static double score(Double confidence) {
        if (confidence == null) return 0.5;           // unknown confidence: medium priority
        double c = Math.max(0, Math.min(1, confidence));
        double span = c < CENTER ? CENTER : 1 - CENTER;
        return 1 - Math.abs(c - CENTER) / span;
    }

    /** Share of reviewed detections the human agreed with (null if nothing was reviewed). */
    public static Double precision(int correct, int wrong) {
        int total = correct + wrong;
        return total == 0 ? null : Math.round(1000.0 * correct / total) / 10.0;
    }
}
