package com.iqoo.iostheme;

/** Time-based response, independent of display refresh rate. */
final class PageMotion {
    static final float HELD = .91f;

    static float clamp(float x) { return Math.min(1f, Math.max(0f, x)); }

    static float ease(float x) {
        x = clamp(x);
        return x * x * (3f - 2f * x);
    }

    static float headerOffset(float pull, float travel) { return -travel * (1f - clamp(pull)); }

    static float headerAlpha(float pull, float held) { return ease(pull * 1.75f) * (1f - clamp(held)); }

    static float spring(float fraction) {
        if (fraction >= 1f) return 1f;
        double t = fraction * .44, omega = 23, damping = .74;
        double decay = omega * damping, frequency = omega * Math.sqrt(1 - damping * damping);
        return (float) (1 - Math.exp(-decay * t) * (Math.cos(frequency * t)
                + decay / frequency * Math.sin(frequency * t)));
    }

    static int target(float y, int size, int step, int current, int hysteresis) {
        float index = (y - size * .5f) / step;
        if (current >= 0 && Math.abs(index - current) <= .5f + (float) hysteresis / step) return current;
        return Math.max(0, Math.min(2, Math.round(index)));
    }
}
