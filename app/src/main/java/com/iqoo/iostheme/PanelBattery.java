package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;

/** Keep the home battery's exact dimensions, moving just the label outside. */
final class PanelBattery {
    static int width(float density) { return Math.round(63f * density); }
    static int height(float density) { return Math.round(14f * density); }
    static float endInset(float density) {
        return Math.max(0f, (BatteryFace.slotWidth(density) - BatteryFace.slotHeight(density) * 27f / 13f) / 2f);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final BatteryFace face;
    private int lastLevel = -1;
    private String label;
    private float textSize;

    PanelBattery(BatteryFace face) {
        this.face = face;
        paint.setTypeface(Build.VERSION.SDK_INT >= 28
                ? Typeface.create(Typeface.SANS_SERIF, 650, false) : Typeface.DEFAULT_BOLD);
        paint.setTextSize(13.5f);
        paint.setTextAlign(Paint.Align.RIGHT);
    }

    void draw(Canvas c, float width, float height, int level, boolean charging,
              boolean fast, boolean saver, int tint, float reveal) {
        draw(c, width, height, level, charging, fast, saver, tint, reveal, 0f);
    }

    void draw(Canvas c, float width, float height, int level, boolean charging,
              boolean fast, boolean saver, int tint, float reveal, float digits) {
        float unit = Math.min(width / 63f, height / 14f);
        if (unit <= 0f) return;
        int save = c.save();
        try {
            c.translate(width - 63f * unit, (height - 14f * unit) * .5f);
            c.scale(unit, unit);
            if (lastLevel != level) {
                lastLevel = level;
                label = level + "%";
                paint.setTextSize(13.5f);
                textSize = 13.5f * Math.min(1f, 30f / paint.measureText(label));
            }
            paint.setColor(tint);
            paint.setTextSize(textSize);
            if (reveal > 0f) {
                int text = c.save();
                float scale = .62f + .38f * reveal;
                c.scale(scale, scale, 30.7f, 7f);
                paint.setAlpha(Math.round(paint.getAlpha() * PageMotion.clamp(reveal)));
                c.drawText(label, 30.7f, 7f - (paint.ascent() + paint.descent()) * .5f, paint);
                c.restoreToCount(text);
            }
            float w = BatteryFace.slotWidth(unit) / unit;
            float h = BatteryFace.slotHeight(unit) / unit;
            c.translate(63f - w, (14f - h) * .5f);
            face.draw(c, w, h, level, charging, fast, saver, tint, digits);
        } finally { c.restoreToCount(save); }
    }
}
