package com.iqoo.iostheme;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.FrameLayout;
import de.robv.android.xposed.XposedHelpers;

/** Build the two native surface views without inflating another set of switch controllers. */
final class PanelSurface {
    private Drawable cardBase;
    private int cardTint;
    private View sample;
    private final Path outline = new Path();
    private View effect, image;
    private static int logged;
    private boolean nativeBase;
    private float radius;
    void bind(ControlCenter.ConnectionCard card, View fallback) {
        View next = card == null ? fallback : card.root.getParent() instanceof View parent ? parent : card.card;
        if (sample == next) return;
        sample = next;
        readMaterial();
    }

    private static boolean copyMaterial(View source, View target) {
        try {
            Object helper = XposedHelpers.callMethod(source, "getMEffectHelper");
            if (helper == null) return false;
            Object light = parameter(helper, "mMaterialParamsLight");
            Object dark = parameter(helper, "mMaterialParamsDark");
            Object current = parameter(helper, "mMaterialParams");
            if (light != null && dark != null) XposedHelpers.callMethod(target, "setLightAndDarkMaterialParam", light, dark);
            else if (current != null) XposedHelpers.callMethod(target, "setMaterialParam", current);
            else return false;
            return true;
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { return false; }
    }

    private static Drawable cloneOf(Drawable source, View view) {
        if (source == null || source.getConstantState() == null) return null;
        Drawable copy = source.getConstantState().newDrawable(view.getResources(), view.getContext().getTheme()).mutate();
        copy.setAlpha(source.getAlpha());
        return copy;
    }

    private static View fromLayout(View source) {
        var resources = source.getResources();
        int id = resources.getIdentifier("vivo_super_qs_tile_connect_layout", "layout", "com.vivo.systemuiplugin");
        if (id != 0) try (var xml = resources.getLayout(id)) {
            while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (xml.getEventType() == org.xmlpull.v1.XmlPullParser.START_TAG
                        && source.getClass().getName().equals(xml.getName()))
                    return (View) XposedHelpers.newInstance(source.getClass(), source.getContext(), xml);
            }
        } catch (Exception | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        return (View) XposedHelpers.newInstance(source.getClass(), source.getContext());
    }

    void attachEffect(FrameLayout target) {
        if (!(sample instanceof FrameLayout host) || !(host.getChildAt(0) instanceof ImageView source)) return;
        try {
            FrameLayout frame = (FrameLayout) fromLayout(host);
            ImageView base = (ImageView) fromLayout(source);
            frame.setId(View.NO_ID); base.setId(View.NO_ID);
            frame.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline out) {
                    out.setRoundRect(0,0,v.getWidth(),v.getHeight(),radius);
                }
            });
            frame.setClipToOutline(true);
            frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            frame.setClickable(false); base.setClickable(false);
            frame.setFocusable(false); base.setFocusable(false);
            frame.addView(base, new FrameLayout.LayoutParams(-1,-1));
            target.addView(frame, 0, new FrameLayout.LayoutParams(-1,-1));
            effect = frame; image = base;
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { report(4); }
    }

    private static void report(int mode) {
        if ((logged & mode) != 0) return;
        logged |= mode;
        de.robv.android.xposed.XposedBridge.log("IQOO-iOS v38 surface " +
                (mode == 1 ? "frame+image blur" : mode == 2 ? "frame+image drawable" : "resource fallback"));
    }

    private static Object parameter(Object helper, String field) {
        try { return XposedHelpers.getObjectField(helper,field); }
        catch (RuntimeException | LinkageError ignored) { return null; }
    }

    private static boolean refresh(View layer, float radius) {
        try {
            XposedHelpers.callMethod(layer,"setCustomRadius",radius,radius);
            XposedHelpers.callMethod(layer,"refreshBlur",true);
            return Boolean.TRUE.equals(XposedHelpers.callMethod(layer,"supportBlur"));
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { return false; }
    }

    void resize(float next) {
        if (effect == null || next <= 0 || !effect.isAttachedToWindow() || radius == next) return;
        radius = next;
        effect.invalidateOutline();
        nativeBase = false;
        try {
            if (sample instanceof ViewGroup host && host.getChildAt(0) instanceof ImageView src && image instanceof ImageView dst) {
                effect.setVisibility(View.VISIBLE);
                effect.setBackground(cloneOf(host.getBackground(),effect));
                effect.setForeground(cloneOf(host.getForeground(),effect));
                dst.setBackground(cloneOf(src.getBackground(),dst));
                dst.setImageDrawable(cloneOf(src.getDrawable(),dst));
                dst.setImageTintList(src.getImageTintList());
                dst.setImageAlpha(src.getImageAlpha());
                dst.setScaleType(src.getScaleType());
                boolean frameParams = copyMaterial(host,effect), imageParams = copyMaterial(src,dst);
                boolean frameBlur = refresh(effect,next), imageBlur = refresh(dst,next);
                boolean blur = frameParams && frameBlur || imageParams && imageBlur;
                nativeBase = blur || dst.getDrawable()!=null || dst.getBackground()!=null || effect.getBackground()!=null;
                report(blur ? 1 : nativeBase ? 2 : 4);
            }
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        effect.setVisibility(nativeBase ? View.VISIBLE : View.INVISIBLE);
        if (effect.getParent() instanceof View parent) parent.invalidate();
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
