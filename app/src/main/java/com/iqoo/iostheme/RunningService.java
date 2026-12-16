package com.iqoo.iostheme;

import android.view.View;
import android.widget.TextView;

import de.robv.android.xposed.XposedHelpers;

import static com.iqoo.iostheme.ControlHeader.NativeProperty;
import static com.iqoo.iostheme.MainHook.find;

/** Move the native click target with its text. The host hit-tests its privacy divider in screen space. */
final class RunningService {
    private static final String LABEL = "服务运行中";
    private static final int BOUND = 0x1f00a032;
    private final View group, service, host;
    private final TextView text;
    private final NativeProperty x, y, alpha, arrow, image;
    private CharSequence original, rendered;
    private boolean running, active, dirty = true;

    static void descriptionChanged(View view) {
        if (view.getTag(BOUND) instanceof RunningService entry) {
            entry.dirty = true;
            view.invalidate();
        }
    }

    static RunningService bind(View group, View root) {
        if (group == null || !(root.getParent() instanceof View host)) return null;
        View service = find(group, "split_front_service");
        if (service == null || !(find(service, "front_service_text") instanceof TextView text)) return null;
        return new RunningService(group, service, text, host);
    }

    private RunningService(View group, View service, TextView text, View host) {
        this.group = group;
        this.service = service;
        this.text = text;
        this.host = host;
        service.setTag(BOUND, this);
        x = new NativeProperty(group, NativeProperty.X);
        y = new NativeProperty(group, NativeProperty.Y);
        alpha = new NativeProperty(group, NativeProperty.ALPHA);
        arrow = new NativeProperty(find(service, "front_service_arrow"), NativeProperty.TRANSITION_ALPHA);
        image = new NativeProperty(find(group, "split_front_service_image"), NativeProperty.TRANSITION_ALPHA);
    }

    private boolean hasServices() {
        // The same TextView is also used for a privacy-only description. Query the
        // native counter only on entry and when SystemUI updates the description.
        try {
            ClassLoader loader = group.getClass().getClassLoader();
            Class<?> dependency = XposedHelpers.findClass("com.android.systemui.Dependency", loader);
            Class<?> fgs = XposedHelpers.findClass("com.android.systemui.qs.FgsManagerController", loader);
            Object container = XposedHelpers.getStaticObjectField(dependency, "sDependency");
            Object manager = XposedHelpers.callMethod(container, "getDependencyInner", fgs);
            return (int) XposedHelpers.callMethod(manager, "getNumRunningPackages") > 0;
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError
                | XposedHelpers.InvocationTargetError ignored) { return false; }
    }

    void follow(float centerX, float centerY) {
        if (group.getVisibility() != View.VISIBLE || service.getVisibility() != View.VISIBLE
                || group.getWidth() <= 0 || text.getWidth() <= 0) {
            restore();
            return;
        }
        if (dirty || text.getText() != rendered) {
            dirty = false;
            boolean ownText = running && text.getText() == rendered;
            if (!ownText) original = text.getText();
            running = hasServices();
            if (running && !ownText) text.setText(LABEL);
            else if (!running && ownText) text.setText(original);
            rendered = text.getText();
        }
        if (!running) {
            releasePosition();
            return;
        }
        float cx = text.getWidth() * .5f;
        float cy = text.getHeight() * .5f;
        for (View v = text; v != group; ) {
            if (!(v.getParent() instanceof View parent)) { restore(); return; }
            cx += v.getX() - parent.getScrollX();
            cy += v.getY() - parent.getScrollY();
            v = parent;
        }
        active = true;
        x.apply(centerX - group.getLeft() - cx);
        y.apply(centerY - group.getTop() - cy);
        arrow.apply(0f);
        image.apply(0f);
        try {
            if (!XposedHelpers.getBooleanField(host, "mPrivacyAndServiceNeedHide")) alpha.apply(1f);
            else alpha.restore();
        } catch (RuntimeException | LinkageError ignored) { alpha.restore(); }
    }

    private void releasePosition() {
        if (!active) return;
        active = false;
        x.restore(); y.restore(); alpha.restore(); arrow.restore(); image.restore();
    }

    void restore() {
        releasePosition();
        if (running && text.getText() == rendered) text.setText(original);
        running = false;
        dirty = true;
        original = rendered = null;
    }
}
