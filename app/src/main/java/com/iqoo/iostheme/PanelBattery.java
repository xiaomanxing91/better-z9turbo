package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Build;

/** Expanded Control Center: percentage before the outline, inside one native battery slot. */
final class PanelBattery {
    static int width(float density) { return Math.round(63f * density); }
    static int height(float density) { return Math.round(14f * density); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Path bolt = new Path();
    private int lastLevel = -1;
    private String label;
    private float textSize;

    PanelBattery() {
        BatteryFace.buildBolt(bolt);
        paint.setTypeface(Build.VERSION.SDK_INT >= 28
                ? Typeface.create(Typeface.SANS_SERIF, 650, false) : Typeface.DEFAULT_BOLD);
        paint.setTextSize(13.5f);
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setStrokeWidth(1f);
    }

    void draw(Canvas c, float width, float height, int level, boolean charging,
              boolean fast, boolean saver, int tint) {
        float unit = Math.min(width / 63f, height / 14f);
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
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(tint);
            paint.setTextSize(textSize);
            c.drawText(label, 31.7f, 7f - (paint.ascent() + paint.descent()) * .5f, paint);

            paint.setAlpha(Color.alpha(tint) * 55 / 100);
            paint.setStyle(Paint.Style.STROKE);
            c.drawRoundRect(36.8f, 1.05f, 59.8f, 12.95f, 3.75f, 3.75f, paint);
            paint.setStyle(Paint.Style.FILL);
            c.drawRoundRect(61.1f, 4.85f, 63f, 9.15f, .95f, .95f, paint);
            if (level > 0) {
                int clip = c.save();
                c.clipRect(38.25f, 2.45f, 38.25f + 20.1f * level / 100f, 11.55f);
                paint.setColor(charging ? 0xff30d158 : saver ? BatteryFace.SAVER_YELLOW :
                        level <= 20 ? 0xffff6258 : tint);
                c.drawRoundRect(38.25f, 2.45f, 58.35f, 11.55f, 2.55f, 2.55f, paint);
                c.restoreToCount(clip);
            }
            if (fast) {
                paint.setColor(Color.BLACK);
                c.translate(45.65f, 3.4f);
                c.drawPath(bolt, paint);
            }
        } finally { c.restoreToCount(save); }
    }
}
