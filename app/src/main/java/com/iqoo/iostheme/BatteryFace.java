package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.os.Build;

/** Shared by the status bars and the in-app sample strip. */
final class BatteryFace {
    static final int SAVER_YELLOW = 0xffffd60a;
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
        buildBolt(bolt);
        terminal.moveTo(25.28f, 4.25f);
        terminal.cubicTo(27.43f, 4.82f, 27.43f, 8.18f, 25.28f, 8.75f);
        terminal.close();
    }

    private static void buildBolt(Path bolt) {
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
    }

    void draw(Canvas c, float width, float height, int level, boolean charging, boolean fastCharging,
              boolean saver, int tint) {
        draw(c, width, height, level, charging, fastCharging, saver, tint, .62f);
    }

    void draw(Canvas c, float width, float height, int level, boolean charging, boolean fastCharging,
              boolean saver, int tint, boolean insideNumber) {
        draw(c, width, height, level, charging, fastCharging, saver, tint, insideNumber ? 1f : 0f);
    }

    void draw(Canvas c, float width, float height, int level, boolean charging, boolean fastCharging,
              boolean saver, int tint, float digitsAlpha) {
        int save = c.save();
        try {
            float unit = Math.min(width / 27f, height / 13f);
            float horizontal = unit;
            c.translate((width - 27 * horizontal) / 2f, (height - 13 * unit) / 2f);
            c.scale(horizontal, unit);
            boolean lightInk = Color.luminance(tint) > .18f;
            boolean saving = !charging && saver;
            boolean low = !charging && !saving && level <= 20;
            boolean normal = !charging && !saving && !low;
            int foreground = saving || normal && lightInk ? 0xff171719 : normal ? 0xffffffff : tint;
            int fill;
            if (charging) fill = lightInk ? 0xff11964a : 0xff30d158;
            else if (saving) fill = SAVER_YELLOW;
            else if (low) fill = lightInk ? 0xffd83132 : 0xffff6258;
            else fill = lightInk ? 0xffffffff : 0xff121214;
            paint.setColor(tint);
            paint.setAlpha(Color.alpha(tint) * 55 / 100);
            c.drawPath(terminal, paint);
            paint.setColor(saving ? 0xffa4a4a6 : normal ? (lightInk ? 0xe5a4a4a6 : 0xe55a5a5c)
                    : (lightInk ? 0xab28313c : 0xabffffff));
            c.drawRoundRect(0, .1f, 24.55f, 12.9f, 4.1f, 4.1f, paint);
            int clip = c.save();
            c.clipRect(0, 0, 24.55f * level / 100f, 13);
            paint.setColor(fill);
            c.drawRoundRect(0, .1f, 24.55f, 12.9f, 4.1f, 4.1f, paint);
            c.restoreToCount(clip);

            if (digitsAlpha <= 0f) {
                if (fastCharging) drawBolt(c, (24.55f - 5.05f) * .5f, tint);
                return;
            }

            // Measure at a large size to avoid rounding a one-pixel gap away.
            String text = Integer.toString(level);
            paint.setColor(Color.TRANSPARENT);
            paint.setAlpha(255);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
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
            paint.setXfermode(null);
            if (fastCharging) {
                float middle = (24.55f - 5.05f) * .5f;
                drawBolt(c, middle + (left + textWidth + gap - middle) * digitsAlpha, tint);
            }
        } finally { c.restoreToCount(save); }
    }

    private void drawBolt(Canvas c, float left, int tint) {
        boltPaint.setColor(tint);
        c.translate(left, 2.72f);
        c.drawPath(bolt, boltPaint);
    }
}
