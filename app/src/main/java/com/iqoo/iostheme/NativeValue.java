package com.iqoo.iostheme;

/** Temporarily own a native animation property, keeping the last value the system wrote. */
final class NativeValue {
    private float system, applied = Float.NaN;

    float take(float current, float next) {
        if (current != applied) system = current;
        applied = next;
        return next;
    }

    float offset(float current, float delta) {
        return take(current, (current == applied ? system : current) + delta);
    }

    float release(float current) {
        float result = current == applied ? system : current;
        applied = Float.NaN;
        return result;
    }
}
