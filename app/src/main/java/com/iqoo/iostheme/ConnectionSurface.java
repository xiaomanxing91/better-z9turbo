package com.iqoo.iostheme;

import android.content.res.Configuration;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.lang.reflect.Constructor;
import java.lang.ref.Reference;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Native material behind a tile on the connections page. */
final class ConnectionSurface {
    private static final String QS = "com.vivo.systemuiplugin.systemui.qs.";
    // The native connection and focus constructors enable these before attaching mBg.
    private static final int GROUP_EFFECTS = 0x4e;
    private static final Set<String> REPORTED = new HashSet<>();

    private final View nativeGroup;
    private final GroupColor groupColor;
    private final ImageView base;
    private final Object helper, light, dark;
    private final Class<?> qsUtils, blurApi;
    private int width, height;
    private final boolean square;
    private boolean nativeBlur, updating, degraded, materialEvaluated;
    private int fallbackColor = Color.DKGRAY;
    private final Runnable inspect = this::report;

    static ConnectionSurface attach(FrameLayout tile, ControlCenter.ConnectionCard card, boolean square) {
        if (card == null || !(card.root.getParent() instanceof FrameLayout sourceFrame)) return null;
        FrameLayout frame = null;
        try {
            if (!(XposedHelpers.getObjectField(card.card, "mBg") instanceof ImageView source)) return null;
            frame = create(sourceFrame.getClass().asSubclass(FrameLayout.class), sourceFrame.getContext());
            ImageView base = create(source.getClass().asSubclass(ImageView.class), source.getContext());
            ConnectionSurface surface = new ConnectionSurface(card.card, base, tile, square);

            frame.setClipChildren(false);
            frame.setClipToPadding(false);
            frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            frame.setClipToOutline(true);
            frame.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline outline) {
                    float radius = square ? v.getHeight() * .24f : v.getHeight() * .5f;
                    outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
                }
            });
            frame.addView(base, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            tile.addView(frame, 0, new FrameLayout.LayoutParams(-1, -1));
            return surface;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | XposedHelpers.InvocationTargetError failure) {
            if (frame != null && frame.getParent() == tile) tile.removeView(frame);
            reportFailure("could not attach native group background", failure);
            return null;
        }
    }

    private static <T> T create(Class<? extends T> type, android.content.Context context)
            throws ReflectiveOperationException {
        Constructor<? extends T> constructor = type.getConstructor(android.content.Context.class);
        return constructor.newInstance(context);
    }

    private ConnectionSurface(View nativeGroup, ImageView base, FrameLayout tile, boolean square) throws ReflectiveOperationException {
        this.square = square;
        this.nativeGroup = nativeGroup;
        groupColor = new GroupColor(nativeGroup);
        this.base = base;
        ClassLoader loader = base.getClass().getClassLoader();
        Class<?> params = XposedHelpers.findClass(QS + "ui.VivoThreeLayerMaterialParamsKt", loader);
        qsUtils = XposedHelpers.findClass(QS + "utils.QsUtils", loader);
        blurApi = XposedHelpers.findClass(PanelSurface.DELEGATOR, loader);
        light = XposedHelpers.callStaticMethod(params, "getQsInActiveMaterialParam");
        dark = XposedHelpers.callStaticMethod(params, "getQsInActiveMaterialParamDark");
        helper = XposedHelpers.callMethod(base, "getMEffectHelper");

        // Each background belongs to its own visible tile, not the hidden first page.
        XposedHelpers.callMethod(base, "setHwlayParentView", tile);
        XposedHelpers.callMethod(base, "addViewEffectFlag", GROUP_EFFECTS);
        // Keep the stock group corner provider for squares, including its theme callbacks.
        if (!square) XposedHelpers.callMethod(helper, "useTileRadius", false);
        base.setBackgroundColor(groupColor());
        XposedHelpers.callMethod(base, "setLightAndDarkMaterialParam", light, dark);
        listen(loader, "RealTimeBlurChangedListener", "setOnRealTimeBlurChangedListener", "onRealTimeBlurChanged");
        listen(loader, "UiModeChangedListener", "setUiModeChangedListener", "onUiModeChanged");
    }

    private void listen(ClassLoader loader, String type, String setter, String callback) {
        Class<?> listener = XposedHelpers.findClass(QS + "utils." + type, loader);
        Object observer = Proxy.newProxyInstance(loader, new Class<?>[]{listener}, (self, method, args) -> {
            if (method.getName().equals(callback)) {
                updateMaterial();
                return null;
            }
            return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(self);
                case "equals" -> self == args[0];
                case "toString" -> type;
                default -> null;
            };
        });
        XposedHelpers.callMethod(base, setter, observer);
    }

    private int groupColor() throws ReflectiveOperationException {
        // getTileBgColor follows the user's Control Center theme, including its no-blur styles.
        int color = groupColor.read();
        if (Color.alpha(color) != 0) fallbackColor = color;
        return color;
    }

    private boolean hasMaterial() {
        return Boolean.TRUE.equals(XposedHelpers.callStaticMethod(blurApi, "hasSetMaterial", base));
    }

    void updateMaterial() {
        if (degraded || updating || !base.isAttachedToWindow()) return;
        if (base.getWidth() <= 0 || base.getHeight() <= 0) {
            // A theme or blur callback can arrive between two identical layouts.
            materialEvaluated = false;
            return;
        }
        updating = true;
        boolean needsClear = true;
        try {
            int color = groupColor();
            boolean allowBlur = Boolean.TRUE.equals(XposedHelpers.callMethod(base, "supportBlur"))
                    && Boolean.TRUE.equals(XposedHelpers.callStaticMethod(qsUtils, "colorSupportBlur", nativeGroup.getContext(), color));
            if (allowBlur) {
                XposedHelpers.callMethod(base, "setLightAndDarkMaterialParam", light, dark);
                XposedHelpers.callMethod(base, "refreshBlur", true);
            }
            nativeBlur = allowBlur && hasMaterial();
            if (!nativeBlur) {
                needsClear = false;
                XposedHelpers.callMethod(base, "clearBlurBg");
            }
            base.setBackgroundColor(nativeBlur ? Color.TRANSPARENT : color);
            materialEvaluated = true;
            queueReport();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | XposedHelpers.InvocationTargetError failure) {
            degrade(needsClear);
            reportFailure("could not update native material", failure);
        } finally {
            updating = false;
        }
    }

    void onAttached() {
        base.removeCallbacks(inspect);
        materialEvaluated = false;
        base.postOnAnimation(() -> {
            if (!materialEvaluated) updateMaterial();
        });
    }

    void resize() {
        if (degraded || !base.isAttachedToWindow() || base.getWidth() <= 0 || base.getHeight() <= 0) return;
        int w = base.getWidth(), h = base.getHeight();
        if (width == w && height == h) {
            if (!materialEvaluated) updateMaterial();
            return;
        }
        try {
            // VivoEffectHelper.onLayoutChange sizes both the native blur and its edge.
            // Only the pill-shaped rows need a different radius.
            if (!square) {
                float next = h * .5f;
                XposedHelpers.callMethod(helper, "setCustomRadius", next, next);
                XposedHelpers.callMethod(helper, "resizePath", 0f, 0f, (float) w, (float) h);
            }
            width = w;
            height = h;
            // Some SystemUI builds register the listeners without invoking them.
            // Evaluate once after the first real layout so the initial report reflects
            // the actual blur capability instead of the default false state.
            if (!materialEvaluated) updateMaterial();
            queueReport();
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError failure) {
            degrade(true);
            reportOnce("could not size native material: " + failure.getClass().getSimpleName());
        }
    }

    private void degrade(boolean needsClear) {
        if (degraded) return;
        // Clearing blur can synchronously notify the material listeners.
        degraded = true;
        nativeBlur = false;
        base.removeCallbacks(inspect);
        if (needsClear) {
            try { XposedHelpers.callMethod(base, "clearBlurBg"); }
            catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        }
        try {
            // A translucent light tint made opaque can hide the white labels.
            int color = fallbackColor | Color.BLACK;
            if (Color.luminance(color) > .18f) {
                color = Color.rgb(Color.red(color) * 7 / 16, Color.green(color) * 7 / 16,
                        Color.blue(color) * 7 / 16);
            }
            base.setBackground(new android.graphics.drawable.ColorDrawable(color));
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError failure) {
            reportOnce("could not restore group color: " + failure.getClass().getSimpleName());
        }
    }

    private void queueReport() {
        if (degraded || width <= 0) return;
        base.removeCallbacks(inspect);
        base.postOnAnimation(inspect);
    }

    private void report() {
        if (!base.isAttachedToWindow()) return;
        String shape = width == height ? "square" : "strip";
        int mode = base.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        String modeName = mode == Configuration.UI_MODE_NIGHT_YES ? "night" : "day";
        String home = "unavailable";
        try {
            if (XposedHelpers.getObjectField(nativeGroup, "mBg") instanceof ImageView source)
                home = describe(source);
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        reportOnce(shape + " " + modeName + " native " + describe(base) + " home " + home);
    }

    private String describe(ImageView layer) {
        String blur = "unknown", edge = "unknown";
        try {
            blur = String.valueOf(XposedHelpers.callStaticMethod(blurApi, "hasSetMaterial", layer));
            Object effect = XposedHelpers.callMethod(layer, "getViewEffect");
            Object ref = XposedHelpers.getObjectField(effect, "mBorderHighLightEffectRef");
            edge = ref instanceof Reference<?> border && border.get() != null ? "present" : "absent";
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
        return "blur=" + blur + " edge=" + edge;
    }

    private static void reportOnce(String message) {
        if (REPORTED.add(message)) XposedBridge.log("IQOO-iOS connection surface " + message);
    }

    private static void reportFailure(String message, Throwable failure) {
        if (REPORTED.add(message)) {
            XposedBridge.log("IQOO-iOS connection surface " + message + ": " + failure);
            XposedBridge.log(failure);
        }
    }
}
