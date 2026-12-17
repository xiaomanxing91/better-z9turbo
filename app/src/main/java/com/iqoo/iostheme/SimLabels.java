package com.iqoo.iostheme;

record SimLabels(String first, String second) {
    static final int MAX = 4;
    static final SimLabels EMPTY = new SimLabels("", "");

    static SimLabels of(boolean enabled, String a, String b) {
        return enabled ? new SimLabels(clean(a),clean(b)) : EMPTY;
    }

    private static String clean(String value) {
        String text = value == null ? "" : value.trim();
        return text.length() <= MAX ? text : "";
    }

    static int carrierLimit(int row, int wifi, float density) {
        // The carrier view has its own start/end margins in the native group.
        return row - Math.max(wifi, Math.round(16*density)) - Math.round(8*density);
    }

    static int carrierWidth(int limit, int start, int badge, int gap, int originalMax) {
        int available = Math.max(1,limit-start-badge-gap);
        return originalMax > 0 ? Math.min(originalMax,available) : available;
    }
}
