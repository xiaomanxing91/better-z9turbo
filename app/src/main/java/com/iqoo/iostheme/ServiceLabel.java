package com.iqoo.iostheme;

import java.util.regex.Pattern;

/** The split-panel label also carries privacy-only descriptions on OriginOS. */
final class ServiceLabel {
    private static final Pattern RUNNING = Pattern.compile(
            "\\s*(?:[1-9][0-9]*\\s*(?:项|个)?\\s*)?服务\\s*(?:正在运行|运行中)\\s*");

    static boolean matches(CharSequence description, int count) {
        if (count == 0 || description == null) return false;
        return RUNNING.matcher(description).matches();
    }
}
