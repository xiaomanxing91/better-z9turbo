package com.iqoo.iostheme;

/** Time-based response, independent of display refresh rate. */
final class PageMotion {
    static final float HELD = .91f;

    static float clamp(float x) { return Math.min(1f, Math.max(0f, x)); }

    static float stretch(float distance, float start, float limit) {
        if (limit <= 0f) return 0f;
        if (distance <= 0f) return Math.max(0f, start + distance * .5f);
        return start + (limit - start) * (float) Math.tanh(.5f * distance / limit);
    }

    static float headerPull(float stretch) { return stretch * .19f; }

    // Advance only on drawable frames. OriginOS can report an entire expansion
    // between two traversals, and several height callbacks in one traversal.
    static final class HeaderTrack {
        private long last = -1;
        private float previous, position;
        private boolean reversing;

        void reset() { last = -1; previous = position = 0; reversing = false; }
        float position() { return position; }

        boolean frame(long now, float target, boolean animate, boolean exiting) {
            target = clamp(target);
            if (target == 0f) { reset(); last = now; return false; }
            long dt = last < 0 ? 0 : Math.max(0, Math.min(40, now - last));
            last = now;
            if (target != previous) reversing = target < previous;
            if (!animate) position = target;
            else if (reversing || exiting) {
                // Don't continue entering while the finger is already reversing.
                position = Math.min(position, position * target / Math.max(target, previous));
            } else if (target > position) {
                position = Math.min(target, position + dt / 410f);
            }
            previous = target;
            return !exiting && !reversing && position < target;
        }
    }

    // Scrubbable damped response. Keep the last few frames tangent to rest.
    static float arrive(float pull, float start) {
        float t = clamp((pull - start) / (1f - start));
        if (t == 0f || t == 1f) return t;
        double phase = 4.65 * t;
        double error = Math.exp(-5.9 * t) * (Math.cos(phase) + 5.9 / 4.65 * Math.sin(phase));
        return (float)(1 - error * (1 - ease((t - .75f) * 4)));
    }

    static float signalArc(float travel) {
        float rest = 1f - travel;
        return rest * (1f + 2.4f * travel);
    }

    static float pop(float pull, float start) {
        return .5f * arrive(pull, start) + .5f * ease((pull - start) / .34f);
    }

    static int pullRoom(int viewport, int content, int maxPull) {
        return Math.max(0, Math.min(maxPull, viewport - content));
    }

    // Keep both squares in each row level. The bottom row follows the full pull.
    static float rowPull(float stretch, int row, int rows) {
        if (rows <= 1) return stretch;
        return stretch * (.32f + .68f * clamp(row / (float) (rows - 1)));
    }

    static float ease(float x) {
        x = clamp(x);
        return x * x * (3f - 2f * x);
    }

    static float shadeSpring(float fraction) {
        double t = 5.6 * clamp(fraction);
        return (float) ((1 - (1 + t) * Math.exp(-t)) / (1 - 6.6 * Math.exp(-5.6)));
    }

    static float shadeHeaderAlpha(float pull, float held) {
        return ease((pull - .10f) / .21f) * (1f - clamp(held));
    }

    static float actionReveal(float progress) { return ease((progress - .36f) / .14f); }

    static float actionScale(float progress) {
        return .58f + .42f * spring(clamp((progress - .36f) / .62f));
    }

    static float batteryTravel(float progress) {
        // Give the eye time to follow the short trip from the corner.
        return .42f * arrive(progress, 0f) + .58f * ease(progress / .77f);
    }

    static float homeFade(float progress) { return 1f - ease(progress / .31f); }

    static float headerAlpha(float pull, float held) { return ease(pull * 1.75f) * (1f - clamp(held)); }

    static float railAlpha(float pull, boolean exiting, float itemAlpha) {
        // A page can hide its native media/edit tile even while the rail is interactive.
        float reveal = ease(pull * 1.4f);
        return exiting ? Math.min(reveal, clamp(itemAlpha)) : reveal;
    }

    static float serviceSpace(float pull, float presence) {
        return ease(pull * 1.4f) * Math.max(0f, presence);
    }

    static float serviceReveal(float pull, float presence) {
        return ease((pull - .12f) * 1.65f) * ease((presence - .14f) / .86f);
    }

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

    // A soft limit near each midpoint keeps the glyph close to its touch target.
    static float pull(float y, int size, int step, int index) {
        float distance = (y - size * .5f - index * step) / (step * .5f);
        return (float) Math.tanh(distance * 1.4f);
    }

    /** A short linear fade-through, starting from the actual displayed frame on retarget. */
    static final class Handoff {
        private static final float SWAP_ALPHA = .08f;
        final int target, duration;
        final float swapAt;
        private final float fadeIn, slide;
        private final float startAlpha, enterAlpha, startMarker;

        Handoff(int page, int target, float alpha, float marker) {
            this.target = target;
            startAlpha = clamp(alpha);
            startMarker = marker;
            // Favorites and Connections share real native tiles. Swap their layout
            // near the bottom of the fade, with no wait or blank frame in between.
            enterAlpha = page == target ? startAlpha : Math.min(startAlpha, SWAP_ALPHA);
            swapAt = 44 * (startAlpha - enterAlpha) / (1 - SWAP_ALPHA);
            fadeIn = 88 * (1 - enterAlpha) / (1 - SWAP_ALPHA);
            slide = 64 * Math.abs(target - marker);
            duration = (int) Math.ceil(Math.max(swapAt + fadeIn, slide));
        }

        float alpha(float ms) {
            if (ms < swapAt) return lerp(startAlpha, enterAlpha, ms / swapAt);
            return fadeIn == 0 ? 1f : lerp(enterAlpha, 1f, (ms - swapAt) / fadeIn);
        }

        float marker(float ms) {
            return lerp(startMarker, target, markerProgress(ms));
        }

        float markerProgress(float ms) { return slide == 0 ? 1f : clamp(ms / slide); }

        private static float lerp(float from, float to, float p) {
            if (p <= 0f) return from;
            if (p >= 1f) return to;
            return from + (to - from) * p;
        }
    }
}
