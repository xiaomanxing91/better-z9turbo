package com.iqoo.iostheme;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

/** All coordinates are local to the original icon. No screen offsets or overlay. */
final class IosIconDrawer {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final BatteryFace battery = new BatteryFace();
    final PanelBattery panelBattery = new PanelBattery(battery);

    boolean control(Canvas canvas, ImageView image) {
        return ControlCenter.drawTileIcon(image, canvas, glyphPaint, path);
    }

    private static int tint(ImageView view, int fallback) {
        ColorStateList list = view.getImageTintList();
        int color = list == null ? fallback : list.getColorForState(view.getDrawableState(), list.getDefaultColor());
        return Color.alpha(color) == 0 ? fallback : color;
    }

    void glyph(Canvas c, ImageView view, StatusGlyph glyph, int fallback) {
        float size = Math.min(Math.min(view.getWidth(), view.getHeight()), 13 * view.getResources().getDisplayMetrics().density);
        glyph.paint(c, glyphPaint, path, view.getWidth() / 2f, view.getHeight() / 2f, size, tint(view, fallback));
    }

    void dualSignal(Canvas c, ImageView view, int upper, int lower, int fallback) {
        float w = view.getWidth(), h = view.getHeight();
        float scale = Math.min(w / 15f, h / 12f);
        c.translate((w - 15 * scale) / 2, (h - 12 * scale) / 2);
        c.scale(scale, scale);
        paint.setColor(tint(view, fallback));
        int alpha = paint.getAlpha() * view.getImageAlpha() / 255;
        for (int i = 0; i < 4; i++) {
            float x = .1f + i * 3.94f;
            paint.setAlpha(i < upper ? alpha : alpha / 4);
            c.drawRoundRect(x, 5.5f - i * 1.72f, x + 2.95f, 8.25f, 1.48f, 1.48f, paint);
            paint.setAlpha(i < lower ? alpha : alpha / 4);
            c.drawRoundRect(x, 9.42f, x + 2.95f, 11.68f, 1.15f, 1.15f, paint);
        }
    }

    // Center the actual RAT drawable, including the carrier-selected 4G/5G variant.
    void networkType(Canvas c, ImageView view, Drawable type) {
        Rect b = type.getBounds();
        float scale = Math.min(view.getWidth() * .98f / b.width(), view.getHeight() * .76f / b.height());
        c.translate(view.getWidth() / 2f, view.getHeight() / 2f);
        c.scale(scale, scale);
        c.translate(-b.exactCenterX(), -b.exactCenterY());
        type.draw(c);
    }

    // The top left of each native mobile slot is also used by the 4G/5G badge.
    void signal(Canvas c, ImageView view, int level, int fallback) {
        float w = view.getWidth(), h = view.getHeight();
        float scale = Math.min(w / 17f, h / 10.5f);
        c.translate((w - 17 * scale) / 2, (h - 10.5f * scale) / 2);
        c.scale(scale, scale);
        paint.setColor(tint(view, fallback));
        int alpha = paint.getAlpha() * view.getImageAlpha() / 255;
        for (int i = 0; i < 4; i++) {
            float left = .12f + 4.56f * i;
            float top = 6.6f - 2.2f * i;
            paint.setAlpha(i < level ? alpha : alpha / 4);
            c.drawRoundRect(left, top, left + 3.06f, 10.5f, 1.53f, 1.53f, paint);
        }
    }

    // Three fan segments. At the weakest connected level only the wedge is bright.
    void wifi(Canvas c, ImageView view, int level, int fallback) {
        float w = view.getWidth(), h = view.getHeight();
        float scale = Math.min(w / 16f, h / 12f);
        c.translate(w / 2, (h + 11 * scale) / 2);
        c.scale(scale, scale);
        paint.setColor(tint(view, fallback));
        int alpha = paint.getAlpha() * view.getImageAlpha() / 255;
        for (int i = 0; i < 3; i++) {
            float r = 10.15f - i * 3.9f;
            // A partial alpha on the middle band distinguishes all four Vivo levels.
            int threshold = i == 2 ? 0 : 3 - i;
            paint.setAlpha(level >= threshold ? alpha : (level == 1 && i == 1 ? alpha / 2 : alpha / 5));
            path.rewind();
            if (i < 2) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(2.55f);
                c.drawArc(-r, -r, r, r, 230, 80, false, paint);
                paint.setStyle(Paint.Style.FILL);
            } else {
                path.moveTo(-2.12f, -2.46f);
                path.quadTo(0, -3.9f, 2.12f, -2.46f);
                path.quadTo(2.54f, -2.05f, 2f, -1.5f);
                path.lineTo(.68f, -.08f);
                path.quadTo(0, .54f, -.68f, -.08f);
                path.lineTo(-2f, -1.5f);
                path.quadTo(-2.54f, -2.05f, -2.12f, -2.46f);
                path.close();
                c.drawPath(path, paint);
            }
        }
    }

    void battery(Canvas c, ImageView view, int level, boolean charging, boolean fastCharging, boolean saver, int tint) {
        battery.draw(c, view.getWidth(), view.getHeight(), level, charging, fastCharging, saver, tint);
    }
}
