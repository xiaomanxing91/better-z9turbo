package com.iqoo.iostheme;

/** Translations relative to the two stock row centres. Wi-Fi is inside firstNet. */
record HeaderRows(float firstNet, float secondNet, float wifi, float anchor) {
    static HeaderRows place(boolean dual, boolean swap, float dy, float height, float cardTop) {
        float gap = dual ? .93f * height : 0;
        float first = swap ? gap : 0;
        return new HeaderRows(first, dual ? gap - first - dy : 0, -first,
                Math.round(.81f * cardTop - gap - height * .5f));
    }
}
