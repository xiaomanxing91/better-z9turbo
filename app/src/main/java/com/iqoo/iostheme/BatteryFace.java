package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Build;

/** Shared by the status bars and the in-app sample strip. */
final class BatteryFace {
    // PD2352M charging slot at 560 dpi. Keep the same frame for every drawable.
    static int slotWidth(float density) { return Math.round(103f * density / 3.5f); }
    static int slotHeight(float density) { return Math.round(42f * density / 3.5f); }
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Rect ink = new Rect();
    private final Path bolt = new Path();
    private final Paint boltPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path terminal = new Path();
    private final Typeface digits = Build.VERSION.SDK_INT >= 28
            ? Typeface.create(Typeface.SANS_SERIF, 750, false) : Typeface.DEFAULT_BOLD;

    BatteryFace() {
        // Match the supplied Apple battery bolt: a rounded upper tip, broad
        // horizontal shoulder, and a long lower tip with a soft point.
        bolt.moveTo(3.47f, .24f);
        bolt.cubicTo(3.66f, -.02f, 3.98f, .10f, 3.84f, .48f);
        bolt.lineTo(3.08f, 2.93f);
        bolt.lineTo(4.72f, 2.93f);
        bolt.cubicTo(5.04f, 2.93f, 5.18f, 3.22f, 4.91f, 3.55f);
        bolt.lineTo(1.29f, 7.03f);
        bolt.cubicTo(.99f, 7.32f, .68f, 7.19f, .84f, 6.76f);
        bolt.lineTo(1.58f, 4.43f);
        bolt.lineTo(.32f, 4.43f);
        bolt.cubicTo(-.02f, 4.43f, -.12f, 4.12f, .22f, 3.76f);
        bolt.close();
        terminal.moveTo(25.58f, 4.52f);
        terminal.cubicTo(27.36f, 5.04f, 27.36f, 7.96f, 25.58f, 8.48f);
        terminal.close();
    }

    void draw(Canvas c, float width, float height, int level, boolean charging, boolean fastCharging,
              boolean saver, int tint) {
        int save = c.save();
        try {
            float unit = Math.min(width / 27f, height / 13f);
            float horizontal = Math.min(width / 27f, unit * 1.1f);
            c.translate((width - 27 * horizontal) / 2f, (height - 13 * unit) / 2f);
            c.scale(horizontal, unit);
            boolean lightInk = Color.luminance(tint) > .18f;
            boolean low = !charging && !saver && level <= 20;
            // Switch the backing colors, never the clock-colored percentage or bolt.
            int fill;
            if (charging) fill = lightInk ? 0xff11964a : 0xff30d158;
            else if (saver) fill = lightInk ? 0xffad7600 : 0xffffcc00;
            else if (low) fill = lightInk ? 0xffd83132 : 0xffff6258;
            else fill = lightInk ? 0xff525963 : 0xffd5d9e0;
            paint.setColor(tint);
            paint.setAlpha(Color.alpha(tint) * 55 / 100);
            c.drawPath(terminal, paint);
            paint.setColor(lightInk ? 0xab28313c : 0xabffffff);
            c.drawRoundRect(0, .1f, 24.55f, 12.9f, 4.95f, 4.95f, paint);
            int clip = c.save();
            c.clipRect(0, 0, 24.55f * level / 100f, 13);
            paint.setColor(fill);
            c.drawRoundRect(0, .1f, 24.55f, 12.9f, 4.95f, 4.95f, paint);
            c.restoreToCount(clip);

            // Measure at a large size to avoid rounding a one-pixel gap away.
            String text = Integer.toString(level);
            paint.setColor(tint);
            paint.setTypeface(digits);
            paint.setTextSize(100f);
            paint.getTextBounds(text, 0, text.length(), ink);
            float symbol = fastCharging ? 5.05f : 0f;
            float gap = fastCharging ? 1.0f : 0f;
            float scale = Math.min(8.26f / Math.max(1, ink.height()),
                    (20.15f - symbol - gap) * horizontal / unit / Math.max(1, ink.width()));
            float textWidth = ink.width() * scale * unit / horizontal;
            float left = (24.55f - textWidth - symbol - gap) * .5f;
            int label = c.save();
            c.translate(left, 6.5f);
            c.scale(scale * unit / horizontal, scale);
            c.drawText(text, -ink.left, -ink.exactCenterY(), paint);
            c.restoreToCount(label);
            if (fastCharging) {
                boltPaint.setColor(tint);
                int boltSave = c.save();
                c.translate(left + textWidth + gap, 2.72f);
                c.drawPath(bolt, boltPaint);
                c.restoreToCount(boltSave);
            }
        } finally { c.restoreToCount(save); }
    }
}
