package com.iqoo.iostheme;

/** Coordinates in the native card's pixels; the whole control, including its input area, moves. */
record ConnectionGeometry(int left, int right, int upper, int lower, int large, int small) {
    static ConnectionGeometry of(int width, int height, int diameter) {
        if (width <= 0 || Math.abs(width - height) > 5 || diameter < width * .28f || diameter > width * .43f)
            return null;
        int pad = Math.round(width * .09f);
        int small = (diameter - Math.round(diameter * .09f)) / 2;
        int right = width - pad - diameter, lower = height - pad - diameter;
        if (small < 1 || right < pad + diameter || lower < pad + diameter) return null;
        return new ConnectionGeometry(pad, right, pad, lower, diameter, small);
    }

    int farSmall() { return right + large - small; }
    int lowerSmall() { return lower + large - small; }

    /** Two rows of three, in the unscaled native card. */
    record Expanded(int left, int top, int step, int side) {
        int x(int index) { return left + index % 3 * step; }
        int y(int index) { return top + index / 3 * step; }
    }

    static Expanded expanded(int width, int height) {
        int side = Math.round(width * .218f), gap = Math.round(width * .058f);
        return new Expanded((width - 3 * side - 2 * gap) / 2,
                (height - 2 * side - gap) / 2, side + gap, side);
    }
}
