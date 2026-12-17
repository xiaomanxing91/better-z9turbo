package com.iqoo.iostheme;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.FrameLayout;
import de.robv.android.xposed.XposedHelpers;

/** Snapshot a native panel surface, clipped to the target's shape. */
final class PanelSurface {
    private Drawable cardBase;
    private int cardTint = 0x40ebebeb;
    private View sample;
    private final Path outline = new Path();
    private View effect;
    private boolean nativeBase;
    private float radius;
    void bind(ControlCenter.ConnectionCard card, View fallback) {
        View next = card == null ? fallback : card.root.getParent() instanceof View parent ? parent : card.card;
        if (sample == next) return;
        sample = next;
        readMaterial();
    }

    // OriginOS can keep the material on either the frame or the image below root_view.
    void attachEffect(FrameLayout target) {
        if (!(sample instanceof ViewGroup host)) return;
        for (View source : new View[]{host, host.getChildAt(0)}) {
            if (source == null) continue;
            try {
                Object helper = XposedHelpers.callMethod(source, "getMEffectHelper");
                if (helper == null) continue;
                Object light = parameter(helper, "mMaterialParamsLight");
                Object dark = parameter(helper, "mMaterialParamsDark");
                Object current = parameter(helper, "mMaterialParams");
                if (current == null && (light == null || dark == null)) continue;
                View layer = (View) XposedHelpers.newInstance(source.getClass(), source.getContext());
                if (light != null && dark != null) XposedHelpers.callMethod(layer, "setLightAndDarkMaterialParam", light, dark);
                else if (current != null) XposedHelpers.callMethod(layer, "setMaterialParam", current);
                else continue;
                if (!Boolean.TRUE.equals(XposedHelpers.callMethod(layer, "supportBlur"))) continue;
                layer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                target.addView(layer, 0, new FrameLayout.LayoutParams(-1,-1));
                effect = layer;
                return;
            } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        }
    }

    private static Object parameter(Object helper, String field) {
        try { return XposedHelpers.getObjectField(helper,field); }
        catch (RuntimeException | LinkageError ignored) { return null; }
    }

    void resize(float next) {
        if (effect == null || next <= 0 || radius == next) return;
        radius = next;
        nativeBase = false;
        try {
            XposedHelpers.callMethod(effect,"setCustomRadius",next,next);
            XposedHelpers.callMethod(effect,"refreshBlur",true);
            nativeBase = Boolean.TRUE.equals(XposedHelpers.callMethod(effect,"supportBlur"));
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        effect.setVisibility(nativeBase ? View.VISIBLE : View.INVISIBLE);
    }

    void readMaterial() {
        if (sample == null) return;
        var res = sample.getResources();
        cardBase = null;
        radius = 0;
        try {
            int id = res.getIdentifier("vivo_qs_tile_color_disabled", "color", "com.vivo.systemuiplugin");
            if (id != 0) cardTint = res.getColor(id, sample.getContext().getTheme());
            var bg = sample.getBackground();
            if (sample instanceof ViewGroup host && host.getChildCount() > 0
                    && host.getChildAt(0) instanceof ImageView layer) {
                if (layer.getDrawable() != null) bg = layer.getDrawable();
                else if (layer.getBackground() != null) bg = layer.getBackground();
            }
            if (bg instanceof android.graphics.drawable.ColorDrawable tint) {
                if (Color.alpha(tint.getColor()) > 0) cardTint = tint.getColor();
            } else if (bg != null && bg.getConstantState() != null && bg.getAlpha() != 0) {
                cardBase = bg.getConstantState().newDrawable(res, sample.getContext().getTheme()).mutate();
                cardBase.setAlpha(bg.getAlpha());
            }
        } catch (RuntimeException | LinkageError ignored) { cardBase = null; }
    }

    void draw(Canvas c, Paint p, float w, float h, float radius) {
        p.setStyle(Paint.Style.FILL);
        if (nativeBase) return;
        if (cardBase != null) {
            cardBase.setBounds(0, 0, (int) w, (int) h);
            outline.rewind();
            outline.addRoundRect(0,0,w,h,radius,radius,Path.Direction.CW);
            int save = c.save();
            try { c.clipPath(outline); cardBase.draw(c); }
            finally { c.restoreToCount(save); }
        } else {
            p.setColor(cardTint);
            c.drawRoundRect(0,0,w,h,radius,radius,p);
        }
    }
}
