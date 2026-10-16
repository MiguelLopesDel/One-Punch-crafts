package com.onepunchcrafts.client.render;

/**
 * Keeps an effect within a GPU time budget as it runs, the way dynamic resolution does: fed with what
 * each frame of the effect really cost, it lowers a quality factor (0..1) when the cost stays over the
 * budget and raises it back when there is room. It moves in steps after a few frames of evidence, not
 * every frame, so the picture does not pulse.
 */
final class AdaptiveQuality {
    /** Below this the clouds visibly break up (blocky, sparse); a slower frame is the lesser evil. */
    static final float MIN = 0.55f;
    /** Frames to wait after a change before judging again (the new cost needs time to show). */
    static final int SETTLE_FRAMES = 12;
    /** Consecutive frames over budget before lowering (a lone slow frame is no evidence), and under it before raising. */
    static final int OVER_FRAMES = 6, UNDER_FRAMES = 30;

    private final double budgetMs;
    private float quality = 1;
    private double average = Double.NaN;
    private int sinceChange, over, under;

    AdaptiveQuality(double budgetMs) {
        this.budgetMs = budgetMs;
    }

    float quality() { return quality; }

    double averageMs() { return average; }

    /** One frame's measured cost of the effect, in milliseconds. */
    void sample(double ms) {
        if (!Double.isFinite(ms) || ms < 0) return;
        average = Double.isNaN(average) ? ms : average * 0.8 + ms * 0.2;
        over = ms > budgetMs * 1.15 ? over + 1 : 0;
        under = ms < budgetMs * 0.7 ? under + 1 : 0;
        if (++sinceChange < SETTLE_FRAMES) return;
        float next = quality;
        if (over >= OVER_FRAMES && average > budgetMs * 1.15) {
            // proportionally to how far over it is, but never collapsing in one step
            next = Math.max(MIN, quality * (float) Math.max(0.7, Math.min(0.92, budgetMs / average)));
        } else if (under >= UNDER_FRAMES && average < budgetMs * 0.7) {
            next = Math.min(1, quality + 0.05f);
        }
        if (next != quality) {
            quality = next;
            sinceChange = 0;
        }
    }

    /** Back to full quality, as when no effect is running and the next one starts on fresh ground. */
    void reset() {
        quality = 1;
        average = Double.NaN;
        sinceChange = over = under = 0;
    }
}
