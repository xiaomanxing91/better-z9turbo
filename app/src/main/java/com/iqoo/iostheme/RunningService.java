package com.iqoo.iostheme;

import android.view.View;
import android.widget.TextView;

import de.robv.android.xposed.XposedHelpers;

import static com.iqoo.iostheme.ControlHeader.NativeProperty;
import static com.iqoo.iostheme.MainHook.find;

/** Mirror only the service entry. The adjacent privacy controls remain native. */
final class RunningService {
    static final String LABEL = "服务运行中";
    private static final int BOUND = 0x1f00a032;
    private final View group, service;
    private final TextView text;
    private final NativeProperty content, image, divider;
    private CharSequence observed;
    private boolean running, dirty = true;
    private int count = -1;

    static void descriptionChanged(View view) {
        if (view.getTag(BOUND) instanceof RunningService entry) {
            entry.dirty = true;
            view.postInvalidateOnAnimation();
        }
    }

    static void countChanged(View view, int count) {
        if (view.getTag(BOUND) instanceof RunningService entry) {
            entry.count = count;
            descriptionChanged(view);
        }
    }

    static RunningService bind(View root) {
        if (root == null) return null;
        View group = find(root, "split_qs_privacy_and_service");
        if (group == null) return null;
        View service = find(group, "split_front_service");
        if (service == null || !(find(service, "front_service_text") instanceof TextView text)) return null;
        if (service.getTag(BOUND) instanceof RunningService existing && existing.text == text) return existing;
        return new RunningService(group, service, text);
    }

    private RunningService(View group, View service, TextView text) {
        this.group = group;
        this.service = service;
        this.text = text;
        service.setTag(BOUND, this);
        content = new NativeProperty(service, NativeProperty.TRANSITION_ALPHA);
        image = new NativeProperty(find(group, "split_front_service_image"), NativeProperty.TRANSITION_ALPHA);
        divider = new NativeProperty(find(group, "privacy_front_service_line_image"), NativeProperty.TRANSITION_ALPHA);
    }

    private int readCount() {
        try {
            ClassLoader loader = group.getClass().getClassLoader();
            Class<?> dependency = XposedHelpers.findClass("com.android.systemui.Dependency", loader);
            Class<?> fgs = XposedHelpers.findClass("com.android.systemui.qs.FgsManagerController", loader);
            Object container = XposedHelpers.getStaticObjectField(dependency, "sDependency");
            Object manager = XposedHelpers.callMethod(container, "getDependencyInner", fgs);
            return (int) XposedHelpers.callMethod(manager, "getNumRunningPackages");
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError
                | XposedHelpers.InvocationTargetError ignored) { return -1; }
    }

    boolean visible() {
        if (!service.isShown() || group.getWidth() <= 0 || text.getVisibility() != View.VISIBLE) return false;
        if (dirty || observed != text.getText()) {
            observed = text.getText();
            dirty = false;
            int current = readCount();
            if (current < 0) current = count;
            running = ServiceLabel.matches(observed, current);
        }
        return running;
    }

    void mirror(boolean show) {
        if (show) {
            content.apply(0f);
            image.apply(0f);
            divider.apply(0f);
        } else {
            content.restore(); image.restore(); divider.restore();
        }
    }

    void restore() {
        mirror(false);
        dirty = true;
    }

    boolean open() {
        if (!visible()) return false;
        try {
            Class<?> action = XposedHelpers.findClass("com.vivo.systemui.statusbar.policy.VivoFrontServiceView",
                    group.getClass().getClassLoader());
            XposedHelpers.callStaticMethod(action, "performServiceInfoClick");
            return true;
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError
                | XposedHelpers.InvocationTargetError ignored) {
            // With a privacy divider, performClick alone would reuse the last touch X.
            View line = find(group, "privacy_front_service_line_image");
            if (line != null && line.getParent() instanceof View parent && parent.isShown()
                    && parent.getAlpha() > 0f) return false;
            return group.performClick();
        }
    }
}
