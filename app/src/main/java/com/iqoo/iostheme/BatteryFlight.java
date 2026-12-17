package com.iqoo.iostheme;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.lang.ref.WeakReference;

/** Bridge the two windows without moving either meter through its parent clip. */
final class BatteryFlight extends Drawable {
    private static WeakReference<View> bar = new WeakReference<>(null), home = new WeakReference<>(null);
    private static final int[] lastHome = new int[2];
    private static int level = -1, tint;
    private static boolean charging, fast, saver;

    static void bindHome(View root) {
        bar = new WeakReference<>(root);
        home.clear();
        lastHome[0] = lastHome[1] = 0;
        level = -1;
    }

    static void home(View icon, int value, boolean plugged, boolean rapid, boolean saving, int color) {
        if (home.get() != icon) home = new WeakReference<>(icon);
        if (icon.isShown()) icon.getLocationOnScreen(lastHome);
        level = value; charging = plugged; fast = rapid; saver = saving; tint = color;
    }

    private final android.animation.ArgbEvaluator blend = new android.animation.ArgbEvaluator();
    private final PanelBattery face = new PanelBattery(new BatteryFace());
    private final int[] xy = new int[2];
    private View window, icons, target;
    private ControlHeader.NativeProperty homeAlpha, meterAlpha;
    private float startX, startY, endX, endY, x, y, progress, reveal, opacity;
    private int width, height, iconsX, iconsY;

    void follow(View icon, float t, float signalY, float outside, float alpha, boolean exiting) {
        View origin = home.get(), root = bar.get();
        if (t >= 1 || icon == null || icon.getWidth() == 0 || !icon.isAttachedToWindow()
                || origin == null || root == null || level < 0 || !origin.isAttachedToWindow()
                || root.getDisplay() == null || icon.getDisplay() == null || root.getDisplay().getDisplayId() != icon.getDisplay().getDisplayId()) {
            stop(); return;
        }
        if (target != icon || window != icon.getRootView()) {
            stop();
            View host = icon.getRootView();
            if (host.getWidth() <= 0 || host.getHeight() <= 0) return;
            host.getLocationOnScreen(xy);
            int left = xy[0], top = xy[1];
            if (origin.isShown()) origin.getLocationOnScreen(lastHome);
            startX = lastHome[0] - left + origin.getWidth();
            startY = lastHome[1] - top + origin.getHeight() * .5f;
            if (startX <= host.getWidth() * .5f || startY <= 0 || startY > host.getHeight() * .15f) return;
            icons = MainHook.find(root, "system_icons");
            if (icons != null) {
                icons.getLocationOnScreen(xy);
                iconsX = xy[0] - left; iconsY = xy[1] - top;
            }
            target = icon;
            window = host;
            homeAlpha = new ControlHeader.NativeProperty(icons != null ? icons : origin, ControlHeader.NativeProperty.TRANSITION_ALPHA);
            meterAlpha = new ControlHeader.NativeProperty(icon, ControlHeader.NativeProperty.TRANSITION_ALPHA);
            setBounds(0, 0, host.getWidth(), host.getHeight());
            host.getOverlay().add(this);
            progress = -1;
        }
        // The outgoing shade can already be transparent while its height is
        // nonzero. Do not hold the other window's system icons invisible then.
        if (exiting) homeAlpha.restore();
        else homeAlpha.apply(0f);
        meterAlpha.apply(0f);
        icon.getLocationInWindow(xy);
        width = icon.getWidth(); height = icon.getHeight();
        float right = xy[0] + width, center = xy[1] + height * .5f - signalY;
        if (exiting) alpha *= PageMotion.ease((t-.08f)/.24f);
        boolean includeHome = !exiting;
        if (progress == t && endX == right && endY == center && opacity == alpha && reveal == outside && drawHome == includeHome) return;
        drawHome = includeHome;
        endX = right; endY = center; progress = t; opacity = alpha; reveal = outside;
        float travel = PageMotion.batteryTravel(t);
        x = startX + (endX - startX) * travel;
        y = startY + (endY - startY) * travel;
        invalidateSelf();
    }

    private boolean drawHome;

    void stop() {
        if (window == null) return;
        window.getOverlay().remove(this);
        homeAlpha.restore(); meterAlpha.restore();
        window = icons = target = null;
        homeAlpha = meterAlpha = null;
    }

    @Override public void draw(Canvas c) {
        if (window == null || opacity <= 0 || level < 0) return;
        float fade = PageMotion.homeFade(progress) * opacity;
        if (drawHome && fade > 0 && icons != null && icons.isAttachedToWindow()) {
            int save = c.save();
            try {
                // Only the system indicators left of the battery. Never copy app content.
                c.translate(iconsX, iconsY);
                float edge = startX - iconsX - BatteryFace.slotWidth(window.getResources().getDisplayMetrics().density);
                c.clipRect(0, 0, edge, icons.getHeight());
                c.saveLayerAlpha(0, 0, edge, icons.getHeight(), Math.round(255 * fade));
                icons.draw(c);
            } finally { c.restoreToCount(save); }
        }
        int save = c.save();
        try {
            c.translate(x - width, y - height * .5f);
            if (opacity < 1) c.saveLayerAlpha(0, 0, width, height, Math.round(255 * opacity));
            int color = (int) blend.evaluate(PageMotion.ease(progress / .35f), tint, Color.WHITE);
            face.draw(c, width, height, level, charging, fast, saver, color, reveal,
                    1f - PageMotion.ease((progress - .08f) / .26f));
        } finally { c.restoreToCount(save); }
    }
    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
