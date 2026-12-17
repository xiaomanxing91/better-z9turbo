package com.iqoo.iostheme;

import android.os.Build;
import android.telephony.SubscriptionManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import de.robv.android.xposed.XposedHelpers;

import static com.iqoo.iostheme.MainHook.find;

/** Keep the native icons and their state, with one motion track for the control-center header. */
final class ControlHeader {
    private static final int INSTALLED = 0x1f00a00d;
    private static final String HOST = "com.vivo.systemui.splitQsStatusBar.VivoSplitQsStatusBarContainer";
    static final int HD = 0x1f00a00e;
    private final ViewGroup root, first, second, rightIcons;
    private final View firstNet, secondNet, meter, extras, extraIcons, wireless, privacy;
    private final View sim1, sim2;
    private CarrierBadge line1, line2;
    private boolean loadingLabels;
    private boolean reloadLabels;
    private SimLabels labels = SimLabels.EMPTY;
    private HeaderRows rows;
    private final NativeProperty slide, opacity, fade, placeholder;
    private final NativeProperty netX, net2X, statesAlpha, statesX, statesY, statesScaleX, statesScaleY;
    private final BatteryFlight flight = new BatteryFlight();
    private float percent = 1f;
    float percent() { return percent; }
    private final Row primary, secondary;
    private View batteryIcon;
    private int originalMeterWidth, assignedMeterWidth;
    private boolean resizePending;
    private final View.OnLayoutChangeListener batteryLayout = (v,l,t,r,b,ol,ot,or,ob) -> checkBattery();
    private int cardTop, dataSlot;

    // The native drag and the spring both interpolate towards this same resting Y.
    // Set the endpoint, leaving the fake status bar and the animated parents alone.
    static void resources(View host) {
        if (!ControlCenter.portrait(host)) return;
        View root = find(host, "vivo_split_qs_status_icons_container");
        if (root == null || find(root, "first_line_qs_status_icon") == null) return;
        float density = host.getResources().getDisplayMetrics().density;
        if (XposedHelpers.getFloatField(host, "mItemPaddingTop") <= 0f) return;
        XposedHelpers.setFloatField(host, "mItemPaddingTop", 92f * density);
        XposedHelpers.setFloatField(host, "mPrivacyPaddingTop", -5f * density);
    }

    static ControlHeader of(View view) {
        return view != null && view.getTag(INSTALLED) instanceof ControlHeader header ? header : null;
    }

    void position(int cardTop) {
        this.cardTop = cardTop;
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                dataSlot = SubscriptionManager.getSlotIndex(SubscriptionManager.getDefaultDataSubscriptionId());
            } catch (RuntimeException ignored) { dataSlot = -1; }
        }
        sizePanelBattery();
        align();
    }

    static boolean expandedMeter(View root, View icon) {
        return root != null && root.getTag(INSTALLED) instanceof ControlHeader header
                && icon.getParent() == header.meter && ControlCenter.portrait(root);
    }

    static void bind(View root) {
        if (!(root instanceof ViewGroup group) || root.getTag(INSTALLED) != null) return;
        ControlHeader header = new ControlHeader(group);
        if (header.first == null || header.second == null || header.firstNet == null
                || header.secondNet == null || header.meter == null || header.rightIcons == null) return;
        root.setTag(INSTALLED, header);
        header.install();
    }

    private ControlHeader(ViewGroup view) {
        root = view;
        first = (ViewGroup) find(root, "first_line_qs_status_icon");
        second = (ViewGroup) find(root, "second_line_qs_status_icon");
        firstNet = find(root, "first_line_network");
        secondNet = find(root, "second_line_network");
        rightIcons = (ViewGroup) find(root, "vivo_split_qs_status_icons_right");
        meter = find(root, "vivo_split_qs_realbar_battery");
        extras = find(root, "extra_system_icon_area");
        extraIcons = find(root, "split_extra_icons");
        wireless = find(root, "vivo_split_qs_status_icons_left");
        privacy = find(root, "split_qs_privacy_and_service");
        slide = new NativeProperty(root, NativeProperty.Y);
        opacity = new NativeProperty(root, NativeProperty.ALPHA);
        fade = new NativeProperty(root, NativeProperty.TRANSITION_ALPHA);
        placeholder = new NativeProperty(find(root, "fake_top_status_bar_view"), NativeProperty.TRANSITION_ALPHA);
        primary = new Row(first);
        secondary = new Row(second);
        netX = new NativeProperty(firstNet, NativeProperty.X);
        net2X = new NativeProperty(secondNet, NativeProperty.X);
        statesAlpha = new NativeProperty(extraIcons, NativeProperty.TRANSITION_ALPHA);
        statesX = new NativeProperty(extras, NativeProperty.X);
        statesY = new NativeProperty(extraIcons, NativeProperty.Y);
        statesScaleX = new NativeProperty(extraIcons, NativeProperty.SCALE_X);
        statesScaleY = new NativeProperty(extraIcons, NativeProperty.SCALE_Y);
        sim1 = find(root, "mobile_group_1");
        sim2 = find(root, "mobile_group_2");
    }

    private static SimLabels readLabels(android.content.Context context) {
        try (var cursor = context.getContentResolver().query(SimLabelProvider.URI, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst())
                return SimLabels.of(true, cursor.getString(0), cursor.getString(1));
        } catch (RuntimeException | LinkageError ignored) { }
        try {
            var saved = new de.robv.android.xposed.XSharedPreferences("com.iqoo.iostheme", SimLabelEditor.FILE);
            return saved.contains(SimLabelEditor.ENABLED) ? SimLabelProvider.from(saved) : null;
        } catch (RuntimeException | LinkageError ignored) { return null; }
    }

    void refreshLabels() {
        if (loadingLabels) { reloadLabels = true; return; }
        loadingLabels = true;
        android.os.AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> {
            SimLabels next = readLabels(root.getContext());
            root.post(() -> {
                loadingLabels = false;
                if (next != null) labels = next;
                if (reloadLabels) { reloadLabels = false; refreshLabels(); }
                align();
            });
        });
    }

    private void install() {
        root.setClipChildren(false);
        first.setClipChildren(false);
        second.setClipChildren(false);
        if (firstNet instanceof ViewGroup group) group.setClipChildren(false);
        for (int i = 1; i <= 2; i++) {
            View hd = find(root, "volte_sim_" + i);
            if (hd != null) {
                hd.setTag(HD, Boolean.TRUE);
                hd.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> collapseHd(v));
                collapseHd(hd);
            }
            if (find(root, "carrier_" + i) instanceof TextView text) {
                text.setLetterSpacing(-.025f);
                text.setSingleLine(true);
            }
        }
        View.OnLayoutChangeListener layout = (v,l,t,r,b,ol,ot,or,ob) -> align();
        for (View view : new View[]{root, first, second, firstNet, secondNet, meter, rightIcons,
                extras, extraIcons, wireless, sim1, sim2, privacy})
            if (view != null) view.addOnLayoutChangeListener(layout);
        refreshLabels();
        meter.addOnLayoutChangeListener(batteryLayout);
        sizePanelBattery();
        align();
    }

    // Native style changes may replace the battery view or reapply the 103px home
    // slot. Reserve space for the label and outline on both levels of the layout.
    private void sizePanelBattery() {
        if (!(meter instanceof ViewGroup group)) return;
        View icon = null;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (MainHook.BATTERY.equals(child.getClass().getName())) { icon = child; break; }
        }
        if (batteryIcon != icon) {
            if (batteryIcon != null) batteryIcon.removeOnLayoutChangeListener(batteryLayout);
            batteryIcon = icon;
            if (icon != null) icon.addOnLayoutChangeListener(batteryLayout);
        }
        ViewGroup.LayoutParams outer = meter.getLayoutParams();
        if (outer == null) return;
        if (icon == null || !ControlCenter.portrait(root)) {
            if (assignedMeterWidth > 0 && outer.width == assignedMeterWidth) {
                outer.width = originalMeterWidth;
                meter.setLayoutParams(outer);
            }
            assignedMeterWidth = 0;
            return;
        }
        float density = root.getResources().getDisplayMetrics().density;
        int width = PanelBattery.width(density), height = PanelBattery.height(density);
        ViewGroup.LayoutParams inner = icon.getLayoutParams();
        if (inner == null) return;
        int needed = width + meter.getPaddingLeft() + meter.getPaddingRight();
        if (inner instanceof ViewGroup.MarginLayoutParams margins) needed += margins.leftMargin + margins.rightMargin;
        if (outer.width != needed) {
            if (assignedMeterWidth == 0 || outer.width != assignedMeterWidth) originalMeterWidth = outer.width;
            assignedMeterWidth = needed;
            outer.width = needed;
            meter.setLayoutParams(outer);
        }
        if (inner.width != width || inner.height != height) {
            inner.width = width;
            inner.height = height;
            icon.setLayoutParams(inner);
        }
    }

    private void checkBattery() {
        if (resizePending) return;
        resizePending = true;
        meter.post(() -> {
            resizePending = false;
            if (meter.isAttachedToWindow()) sizePanelBattery();
        });
    }

    void follow(float pull, float offset, float alpha, float flightAlpha, boolean exiting) {
        if (first.getHeight() <= 0 || !(root.getParent() instanceof View host)
                || !HOST.equals(host.getClass().getName())) { flight.stop(); return; }
        // Use absolute endpoints. OriginOS can write Y=0 to the parent and alpha=0 to
        // both rows on consecutive drag frames; do not add offsets to those values.
        float d = root.getResources().getDisplayMetrics().density;
        float y = rowY();
        float travel = PageMotion.arrive(pull, .10f);
        float rise = Math.max(0, y + first.getHeight() * .5f - 19f * d);
        float arc = PageMotion.signalArc(travel);
        float signalY = -rise * (1f - travel);
        slide.apply(offset + signalY);
        netX.apply(23f*d*arc);
        net2X.apply(23f*d*arc);
        setPercent(PageMotion.pop(pull, .24f));
        float state = PageMotion.pop(pull, .34f);
        float scale = .68f + .32f * state;
        statesAlpha.apply(PageMotion.clamp(state));
        statesScaleX.apply(scale); statesScaleY.apply(scale);
        statesX.apply(extraIcons == null ? 0 : extraIcons.getWidth() * .5f * (1f - scale));
        statesY.apply(-6f*d*(1f-state));
        opacity.apply(1f);
        fade.apply(alpha);
        primary.place(y);
        secondary.place(y);
        flight.follow(batteryIcon, pull, signalY, percent, flightAlpha, exiting);
        placeholder.apply(0f);
    }

    private void setPercent(float value) {
        if (percent == value) return;
        percent = value;
        if (batteryIcon != null) batteryIcon.invalidate();
    }

    void suppressClosingFrame() {
        flight.stop();
        fade.apply(0f);
        placeholder.apply(0f);
    }

    void restore() {
        slide.restore(); opacity.restore(); fade.restore(); placeholder.restore();
        primary.restore(); secondary.restore();
        netX.restore(); net2X.restore(); flight.stop();
        statesAlpha.restore(); statesX.restore(); statesY.restore();
        statesScaleX.restore(); statesScaleY.restore(); setPercent(1f);
    }

    private float rowY() { return rows == null ? Math.round(top() * .81f - first.getHeight() * .5f) : rows.anchor(); }

    private float top() { return cardTop > 0 ? cardTop : 126f * root.getResources().getDisplayMetrics().density; }

    static void collapseHd(View badge) {
        if (badge.getVisibility() != View.VISIBLE) return;
        try {
            int id = XposedHelpers.getIntField(badge, "currResId");
            String name = id <= 0 ? "" : badge.getResources().getResourceEntryName(id);
            if (!name.contains("vowifi") && !name.contains("wifi_call")) badge.setVisibility(View.GONE);
        } catch (RuntimeException ignored) { /* Unknown resources keep their native visibility. */ }
    }

    private void align() {
        if (first.getHeight() <= 0 || meter.getWidth() <= 0) return;
        boolean portrait = ControlCenter.portrait(root);
        float density = root.getResources().getDisplayMetrics().density;
        float dy = second.getTop() + second.getHeight() * .5f - first.getTop() - first.getHeight() * .5f;
        boolean dual = portrait && second.getVisibility() == View.VISIBLE && secondNet.getVisibility() == View.VISIBLE
                && secondNet.getWidth() > 0 && dy > 0 && dy < first.getHeight() * 1.6f;
        dual &= sim1 != null && sim2 != null && sim1.getVisibility() == View.VISIBLE && sim2.getVisibility() == View.VISIBLE;
        boolean secondPrimary = dual && dataSlot == 1 && sim2.getParent() == secondNet;
        boolean hasExtras = portrait && extraIcons != null && extras != null && second.getVisibility() == View.VISIBLE
                && extras.getVisibility() == View.VISIBLE && extraIcons.getVisibility() == View.VISIBLE && extraIcons.getWidth() > 0;
        rows = HeaderRows.place(dual || hasExtras, secondPrimary, dy, first.getHeight(), top());
        View wifi = wireless == null ? null : find(wireless,"wifi_combo");
        int limit = SimLabels.carrierLimit(firstNet.getWidth(),wifi == null ? 0 : wifi.getWidth(),density);
        line1 = CarrierBadge.bind(root, line1, 1, portrait ? labels.first() : "", limit);
        line2 = CarrierBadge.bind(root, line2, 2, portrait ? labels.second() : "", limit);
        // The first native row owns Wi-Fi and the battery even when SIM 2 carries data.
        firstNet.setTranslationY(rows.firstNet());
        secondNet.setTranslationY(rows.secondNet());
        if (wireless != null) {
            wireless.setTranslationY(rows.wifi());
            wireless.setTranslationX(secondPrimary && sim1 != null ? sim2.getWidth() - sim1.getWidth() : 0);
        }
        if (extras != null && extraIcons != null) {
            extras.setTranslationY(hasExtras ? first.getHeight() * .93f - dy : 0);
            int edge = rightEdge(batteryIcon != null ? batteryIcon : meter) - rightEdge(extraIcons);
            // The battery drawing has an inset inside its 103px slot, unlike the status icon group.
            extraIcons.setTranslationX(hasExtras ? edge - PanelBattery.endInset(density) : 0);
        }
        if (!portrait || !(root.getParent() instanceof View host) || !HOST.equals(host.getClass().getName())) return;
        try {
            if (XposedHelpers.getFloatField(host, "mItemPaddingTop") <= 0) return;
            XposedHelpers.setFloatField(host, "mItemPaddingTop", rowY());
            if (privacy != null && privacy.getHeight() > 0)
                XposedHelpers.setFloatField(host, "mPrivacyPaddingTop", top() * .48f - privacy.getTop() - privacy.getHeight() * .5f);
        } catch (RuntimeException | LinkageError ignored) { /* Use native endpoints on other builds. */ }
    }

    private int rightEdge(View view) {
        int x = view.getWidth();
        while (view != root && view.getParent() instanceof View parent) {
            x += view.getLeft();
            view = parent;
        }
        return x;
    }

    private static final class Row {
        final NativeProperty x, y, opacity;

        Row(View view) {
            x = new NativeProperty(view, NativeProperty.X);
            y = new NativeProperty(view, NativeProperty.Y);
            opacity = new NativeProperty(view, NativeProperty.ALPHA);
        }

        void place(float top) { x.apply(0f); y.apply(top); opacity.apply(1f); }
        void restore() { x.restore(); y.restore(); opacity.restore(); }
    }

    static final class NativeProperty {
        static final int X = 0, Y = 1, ALPHA = 2, TRANSITION_ALPHA = 3, SCALE_X = 4, SCALE_Y = 5;
        private final View view;
        private final int type;
        private final NativeValue value = new NativeValue();

        NativeProperty(View view, int type) { this.view = view; this.type = type; }

        void apply(float target) {
            if (view == null) return;
            float current = read();
            write(current, value.take(current, target));
        }

        void restore() {
            if (view == null) return;
            float current = read();
            write(current, value.release(current));
        }

        private float read() {
            return switch (type) {
                case X -> view.getTranslationX();
                case Y -> view.getTranslationY();
                case ALPHA -> view.getAlpha();
                case SCALE_X -> view.getScaleX();
                case SCALE_Y -> view.getScaleY();
                default -> view.getTransitionAlpha();
            };
        }

        private void write(float current, float target) {
            if (current == target) return;
            switch (type) {
                case X -> view.setTranslationX(target);
                case Y -> view.setTranslationY(target);
                case ALPHA -> view.setAlpha(target);
                case SCALE_X -> view.setScaleX(target);
                case SCALE_Y -> view.setScaleY(target);
                default -> view.setTransitionAlpha(target);
            }
        }
    }
}
