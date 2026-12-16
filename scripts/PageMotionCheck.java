package com.iqoo.iostheme;

/** Run with javac alongside PageMotion.java, without an Android runtime. */
public final class PageMotionCheck {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    public static void main(String[] args) {
        int frames = 0;
        for (int hz : new int[]{60, 90, 120, 144}) {
            float peak = 0f;
            for (int f = 0; f <= hz; f++) {
                float t = (float) f / hz;
                float spring = PageMotion.spring(t);
                check(spring >= 0 && spring <= 1.05f, "excess bounce");
                peak = Math.max(peak, spring);
                float released = PageMotion.HELD + (1 - PageMotion.HELD) * spring;
                check(released >= .90f && released < 1.01f, "unstable scale");
                check(PageMotion.headerAlpha(t, 1f) == 0f, "top visible while scrubbing");
                check(PageMotion.headerOffset(t, 400) <= 0f, "overshoot on drag");
                if (f > 0) check(PageMotion.headerOffset(t, 400) > PageMotion.headerOffset((f - 1f) / hz, 400), "stalled header");
                frames++;
            }
            check(peak > 1.015f && PageMotion.spring(1) == 1f, "spring does not settle");
        }
        check(PageMotion.headerAlpha(0, 0) == 0 && PageMotion.headerAlpha(1, 0) == 1, "header endpoints");
        check(PageMotion.headerAlpha(.3f, 0) > .25f, "late header");
        for (int factor : new int[]{1, 2, 3, 4}) {
            int active = 0, changes = 0;
            for (int y : new int[]{17, 40, 42, 40, 45, 65, 88, 90, 88, 94, 113, 135, 89, 85, 65, 38, 37, 17, -5}) {
                int hit = PageMotion.target(y * factor, 34 * factor, 48 * factor, active, 3 * factor);
                if (active != hit) changes++;
                active = hit;
            }
            check(active == 0 && changes == 4, "oscillating page boundary");
            check(PageMotion.target(113 * factor, 34 * factor, 48 * factor, 0, 3 * factor) == 2, "fast drag skipped last page");
        }
        System.out.println("PASS: " + frames + " motion samples; rail sweeps at four densities, jitter and direct first-to-last jump");
    }
}
