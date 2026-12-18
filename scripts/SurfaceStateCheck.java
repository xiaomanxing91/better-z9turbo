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

    private static class NativeGroup {
        int color = 0x668899AA;
        private int getTileBgColor() { return color; }
    }

    private static final class ConnectionGroup extends NativeGroup {
        private int getTileBgColor(int state) { throw new AssertionError("wrong overload"); }
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        ConnectionGroup group = new ConnectionGroup();
        GroupColor color = new GroupColor(group);
        require(color.read() == group.color, "private parent color getter");
        group.color = 0xFF121212;
        require(color.read() == group.color, "reread after theme change");
        for (int argb : new int[]{0x66121212, 0x00121212, 0xFF121212}) {
            group.color = argb;
            require(color.read() == argb, "alpha-only change lost: " + Integer.toHexString(argb));
        }
        try {
            new GroupColor(new Object());
            throw new AssertionError("missing getter accepted");
        } catch (NoSuchMethodException expected) { }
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
        state.resize(2, 0, 0, 0f);
        require(state.materialUpdates == 4 && state.width == 400 && state.height == 800
                        && state.radius == 32f,
                "zero-size relayout does not discard stable material geometry");
        state.resize(2, 400, 800, 32f);
        require(state.materialUpdates == 4, "restoring the same geometry does not refresh twice");
        state.resize(2, 400, 800, 28f);
        require(state.materialUpdates == 5 && state.radius == 28f, "radius-only change is applied");
        state.resize(1, 400, 800, 28f);
        state.resize(1, 400, 800, 28f);
        require(state.materialUpdates == 6 && state.mode == 1, "return to day refreshes exactly once");
        System.out.println("PASS: group color alpha; surface model day/night, rotation, radius and zero-size recovery");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
