package com.iqoo.iostheme;

import android.graphics.*;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.FrameLayout;
import de.robv.android.xposed.XposedHelpers;

/** Build the two native surface views without inflating another set of switch controllers. */
final class PanelSurface {
    static final String DELEGATOR = "com.vivo.blur.VivoMaterialBlurDelegator";
    private static final int STYLE = 0x1f00a041;
    private record Style(int first, int second, int theme) { }

    // XML does not include the material the plugin assigns after inflation.
    // A layer may be styled before it has a parent. Only read the two style
    // IDs back from the actual first-page connection card.
    static void assigned(View view, int first, int second) {
        if (view == null) return;
        String type = view.getClass().getName();
        if (!type.endsWith(".VivoEffectFrameLayout") && !type.endsWith(".VivoEffectImageView")) return;
        view.setTag(STYLE, new Style(first, second, night(view)));
    }

    private static boolean hasMaterial(View layer) {
        try {
            Class<?> api = XposedHelpers.findClass(DELEGATOR,layer.getClass().getClassLoader());
            return Boolean.TRUE.equals(XposedHelpers.callStaticMethod(api,"hasSetMaterial",layer));
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { return false; }
    }

    private boolean applyLiveStyle(View source, View target) {
        if (!(source.getTag(STYLE) instanceof Style style) || style.theme != mode) return false;
        try {
            Class<?> api = XposedHelpers.findClass(DELEGATOR,source.getClass().getClassLoader());
            XposedHelpers.callStaticMethod(api,"setMaterial",target,style.first,style.second);
            return hasMaterial(target);
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { return false; }
    }
    private Drawable cardBase;
    private int cardTint;
    private View sample;
    private final Path outline = new Path();
    private View effect, image;
    private static int logged;
    private boolean nativeBase;
    private float radius;
    private int effectWidth, effectHeight;
    private int mode;
    private boolean wide;
    private static int night(View view) {
        // Plugin ContextThemeWrappers can stay in night mode across a system switch.
        int system = android.content.res.Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return system != 0 ? system : view.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
    }
    void bind(ControlCenter.ConnectionCard card, View fallback) {
        bind(card,fallback,false);
    }

    void bind(ControlCenter.ConnectionCard card, View fallback, boolean strip) {
        View next = card == null ? fallback : card.root.getParent() instanceof View parent ? parent : card.card;
        wide = false;
        if (strip && card != null) {
            View zen = ControlCenter.child(card.grid,"zen_mode_container");
            if (zen != null && zen.getParent() instanceof View group && group.getParent() instanceof FrameLayout frame
                    && frame.getChildAt(0) instanceof ImageView && frame.getWidth() > frame.getHeight()) {
                next = frame;
                wide = true;
            }
        }
        if (sample == next) return;
        sample = next;
        readMaterial();
    }

    private static boolean copyMaterial(View source, View target, int mode) {
        try {
            Object helper = XposedHelpers.callMethod(source, "getMEffectHelper");
            if (helper == null) return false;
            Object light = parameter(helper, "mMaterialParamsLight");
            Object dark = parameter(helper, "mMaterialParamsDark");
            Object current = parameter(helper, "mMaterialParams");
            // Unregistered copies do not receive the plugin's theme callback.
            // Give the helper the active variant explicitly on each mode change.
            Object selected = mode == Configuration.UI_MODE_NIGHT_NO ? light :
                    mode == Configuration.UI_MODE_NIGHT_YES ? dark : null;
            if (selected != null) XposedHelpers.callMethod(target, "setMaterialParam", selected);
            else if (light != null && dark != null) XposedHelpers.callMethod(target, "setLightAndDarkMaterialParam", light, dark);
            else if (current != null && (mode == 0 || mode == (source.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK)) && current != (mode == Configuration.UI_MODE_NIGHT_NO ? dark : light))
                XposedHelpers.callMethod(target, "setMaterialParam", current);
            else return false;
            return true;
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { return false; }
    }

    // Inflate the real plugin tree so its style, child LayoutParams, edge layer
    // and onFinishInflate callbacks are the same as on the first page. Only
    // the effect shell is attached. Never attach a second set of tile buttons.
    private FrameLayout inflateShell(FrameLayout host) {
        var context = host.getContext();
        String layout = wide ? "vivo_super_qs_tile_focus_layout" : "vivo_super_qs_tile_connect_layout";
        int id = host.getResources().getIdentifier(layout, "layout", "com.vivo.systemuiplugin");
        if (id == 0) return null;
        FrameLayout staging = new FrameLayout(context);
        android.view.LayoutInflater.from(context).cloneInContext(context).inflate(id,staging,true);
        View content = ControlCenter.child(staging,wide ? "super_qs_tile_group" : "root_view");
        if (content == null || !(content.getParent() instanceof FrameLayout frame)
                || frame.getClass() != host.getClass() || !(frame.getChildAt(0) instanceof ImageView)) return null;
        frame.removeView(content);
        if (frame.getParent() instanceof ViewGroup parent) parent.removeView(frame);
        return frame;
    }

    void attachEffect(FrameLayout target) {
        if (!(sample instanceof FrameLayout host) || !(host.getChildAt(0) instanceof ImageView source)) return;
        try {
            FrameLayout frame = inflateShell(host);
            if (frame == null) { report(4); return; }
            ImageView base = (ImageView) frame.getChildAt(0);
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
            base.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));
            target.addView(frame, 0, new FrameLayout.LayoutParams(-1,-1));
            effect = frame; image = base;
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { report(4); }
    }

    private static void report(int mode) {
        if ((logged & mode) != 0) return;
        logged |= mode;
        de.robv.android.xposed.XposedBridge.log("IQOO-iOS v" + BuildConfig.VERSION_CODE + " surface " +
                (mode == 8 ? "live connection material verified" : mode == 1 ? "frame+image blur" :
                        mode == 2 ? "frame+image drawable" : "resource fallback"));
    }

    private static Object parameter(Object helper, String field) {
        try { return XposedHelpers.getObjectField(helper,field); }
        catch (RuntimeException | LinkageError ignored) { return null; }
    }

    private static boolean refresh(View layer, float radius) {
        try {
            XposedHelpers.callMethod(layer,"setCustomRadius",radius,radius);
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        try {
            XposedHelpers.callMethod(layer,"refreshBlur",true);
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        return hasMaterial(layer);
    }

    private static void resumeEdge(View layer) {
        try { XposedHelpers.callMethod(layer,"resumeBorderHLDraw"); }
        catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
    }

    void resize(float next) {
        if (sample == null || next <= 0) return;
        if (mode != night(sample)) readMaterial();
        if (effect == null || !effect.isAttachedToWindow()) return;
        int currentWidth = effect.getWidth(), currentHeight = effect.getHeight();
        boolean geometryChanged = effectWidth != currentWidth || effectHeight != currentHeight;
        if (radius == next && !geometryChanged) return;
        radius = next;
        effectWidth = currentWidth;
        effectHeight = currentHeight;
        effect.invalidateOutline();
        nativeBase = false;
        try {
            if (sample instanceof ViewGroup host && host.getChildAt(0) instanceof ImageView src && image instanceof ImageView dst) {
                effect.setVisibility(View.VISIBLE);
                // Keep the plugin's own drawables, tint and foreground. Cloning
                // from the hidden tile loses its runtime blur and border state.
                copyMaterial(host,effect,mode);
                copyMaterial(src,dst,mode);
                boolean frameBlur = refresh(effect,next), imageBlur = refresh(dst,next);
                boolean liveFrame = applyLiveStyle(host,effect), liveImage = applyLiveStyle(src,dst);
                resumeEdge(effect);
                resumeEdge(dst);
                if (liveFrame || liveImage) report(8);
                frameBlur |= liveFrame;
                imageBlur |= liveImage;
                boolean blur = frameBlur || imageBlur;
                nativeBase = blur || dst.getDrawable()!=null || dst.getBackground()!=null
                        || effect.getBackground()!=null || effect.getForeground()!=null;
                report(blur ? 1 : nativeBase ? 2 : 4);
            }
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        effect.setVisibility(nativeBase ? View.VISIBLE : View.INVISIBLE);
        if (effect.getParent() instanceof View parent) parent.invalidate();
    }

    void readMaterial() {
        if (sample == null) return;
        mode = night(sample);
        var res = sample.getResources();
        cardBase = null;
        cardTint = Color.TRANSPARENT;
        radius = 0;
        nativeBase = false;
        try {
            boolean sameTheme = mode == (res.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
            if (!sameTheme) {
                Configuration config = new Configuration();
                config.uiMode = mode;
                res = sample.getContext().createConfigurationContext(config).getResources();
            }
            int id = res.getIdentifier("vivo_qs_tile_color_disabled", "color", "com.vivo.systemuiplugin");
            if (id != 0) cardTint = res.getColor(id, null);
            // A detached night drawable can outlive a configuration change. Use the
            // plugin's day resource until the live light material becomes available.
            if (!sameTheme || mode == Configuration.UI_MODE_NIGHT_NO && id != 0) return;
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
        if (sample != null && night(sample) != mode) {
            readMaterial();
            if (effect != null) effect.post(() -> resize(radius));
        }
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
