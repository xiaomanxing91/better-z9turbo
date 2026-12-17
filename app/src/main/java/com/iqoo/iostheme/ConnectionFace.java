package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

/** The compact group and the connection page use the same switch faces. */
final class ConnectionFace {
    // Composite the plane's white wash once. Native tiles already have different
    // backplates, so drawing a second translucent wash over each changes its tone.
    static final int OFF = 0xff79797b;

    static int color(ControlSymbol symbol, boolean on) {
        if (!on) return OFF;
        return switch (symbol) {
            case AIRPLANE -> 0xffffad3f;
            case CELLULAR, HOTSPOT -> 0xff50bd71;
            case WIFI, SHARE, BLUETOOTH, VPN -> 0xff4c99ff;
            default -> OFF;
        };
    }

    static void draw(Canvas canvas, Paint paint, Path path, float x, float y, float size,
                     ControlSymbol symbol, boolean on, float ratio) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color(symbol, on));
        canvas.drawCircle(x, y, size * .5f, paint);
        symbol.paint(canvas, paint, path, x, y, size * ratio, Color.WHITE, on);
    }
}
