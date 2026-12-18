package com.iqoo.iostheme;

/** Offline state-machine checks for surface theme and geometry transitions. */
public final class SurfaceStateCheck {
    private static final class SurfaceState {
        int mode;
        int width, height;
        float radius;
        int materialUpdates;
        boolean evaluated;

        void resize(int nextMode, int nextWidth, int nextHeight, float nextRadius) {
            if (nextWidth <= 0 || nextHeight <= 0) return;
            boolean themeChanged = mode != nextMode;
            boolean geometryChanged = width != nextWidth || height != nextHeight;
            boolean radiusChanged = Float.compare(radius, nextRadius) != 0;
            if (!themeChanged && !geometryChanged && !radiusChanged) return;
            mode = nextMode;
            width = nextWidth;
            height = nextHeight;
            radius = nextRadius;
            materialUpdates++;
            evaluated = true;
        }
    }

    public static void main(String[] args) {
        SurfaceState state = new SurfaceState();
        state.resize(1, 0, 0, 28f);
        require(state.materialUpdates == 0 && !state.evaluated,
                "zero-size pre-layout does not evaluate material");
        state.resize(1, 0, 400, 28f);
        require(state.materialUpdates == 0 && !state.evaluated,
                "partially measured layout does not evaluate material");
        state.resize(1, 400, 400, 28f);
        require(state.materialUpdates == 1, "first layout evaluates material");
        state.resize(1, 400, 400, 28f);
        require(state.materialUpdates == 1, "same-size repeat is deduplicated");
        state.resize(2, 400, 400, 28f);
        require(state.materialUpdates == 2 && state.mode == 2, "night switch reevaluates material");
        state.resize(2, 800, 400, 28f);
        require(state.materialUpdates == 3 && state.width == 800 && state.height == 400,
                "rotation or strip geometry reevaluates material");
        state.resize(2, 400, 800, 32f);
        require(state.materialUpdates == 4 && state.radius == 32f,
                "portrait geometry and radius update are observed");
        System.out.println("PASS: day/night, duplicate resize, and rotation geometry transitions");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
