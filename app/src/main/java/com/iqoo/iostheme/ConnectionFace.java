package com.iqoo.iostheme;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

/** The compact group and the connection page use the same switch faces. */
final class ConnectionFace {
    // The live tile and the large-page button have different backplates.
    // Resolve the same opaque face on both so neither darkens on a second pull.
    private static int offColor() {
        int flags = android.content.res.Resources.getSystem().getConfiguration().uiMode;
        return (flags & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES ? 0xff79797b : 0xffadaeb2;
    }
    static final ControlSymbol[] GROUP = {ControlSymbol.AIRPLANE, ControlSymbol.SHARE, ControlSymbol.WIFI,
            ControlSymbol.CELLULAR, ControlSymbol.BLUETOOTH, ControlSymbol.HOTSPOT, ControlSymbol.MORE};
    private static final Bitmap[] masks = new Bitmap[ControlSymbol.values().length];
    private static final int EDGE = 128;
    private static final int CONTENT = 120;
    private static final Paint white = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    static { white.setColor(Color.WHITE); }

    static int color(ControlSymbol symbol, boolean on) {
        if (!on) return offColor();
        return switch (symbol) {
            case AIRPLANE -> 0xffffb54d;
            case CELLULAR, HOTSPOT -> 0xff5bcc77;
            case WIFI, SHARE, BLUETOOTH, VPN -> 0xff4c99ff;
            default -> offColor();
        };
    }

    static void background(Canvas canvas, Paint paint, float x, float y, float size,
                           ControlSymbol symbol, boolean on) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color(symbol, on));
        canvas.drawCircle(x, y, size * .5f, paint);
    }

    // The panel can recolour individual strokes differently, even within the
    // same glyph. Cache only coverage, never RGB or the switch background.
    static void icon(Canvas canvas, ControlSymbol symbol, float x, float y, float size, int alpha) {
        Bitmap mask = masks[symbol.ordinal()];
        if (mask == null) {
            mask = Bitmap.createBitmap(EDGE, EDGE, Bitmap.Config.ALPHA_8);
            mask.setDensity(Bitmap.DENSITY_NONE);
            symbol.paint(new Canvas(mask), new Paint(Paint.ANTI_ALIAS_FLAG), new Path(),
                    EDGE / 2f, EDGE / 2f, CONTENT, Color.WHITE, false);
            masks[symbol.ordinal()] = mask;
        }
        int save = canvas.save();
        try {
            canvas.translate(x, y);
            canvas.scale(size / CONTENT, size / CONTENT);
            white.setAlpha(alpha);
            canvas.drawBitmap(mask, -EDGE / 2f, -EDGE / 2f, white);
        } finally { canvas.restoreToCount(save); }
    }

    static void draw(Canvas canvas, Paint paint, float x, float y, float size,
                     ControlSymbol symbol, boolean on, float ratio) {
        background(canvas, paint, x, y, size, symbol, on);
        icon(canvas, symbol, x, y, size * ratio, 255);
    }
}
