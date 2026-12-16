package com.iqoo.iostheme;

import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.telephony.SubscriptionManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;

import java.util.ArrayList;

import de.robv.android.xposed.XposedHelpers;

/** Keep native layouts and track the two signal sources independently of shade alpha. */
final class NetworkRow implements ViewTreeObserver.OnPreDrawListener {
    static final int SUPPRESS = 0x1f00a005;
    private static final int ROW = 0x1f00a006;
    static final int COMBINED = 0x1f00a007, TYPE = 0x1f00a008;
    private static final int EMPTY_SLOT = 0x1f00a00a;
    private static final String WIFI_SLOT = "com.android.systemui.statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView";
    private final ArrayList<Slot> slots = new ArrayList<>();
    private final View root;
    private final ViewTreeObserver observer;
    private final boolean compact;
    private long nextDataCheck;
    private int dataId = -1;

    private NetworkRow(View root) {
        this.root = root;
        compact = !"shade".equals(MainHook.surface(root));
        observer = root.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
        root.setTag(ROW, this);
    }

    static void watch(View root, View icon, boolean wifi) {
        if (icon.getTag(ROW) != null || !(icon instanceof ImageView image)) return;
        String group = wifi ? "wifi_group" : "mobile_group";
        int id = icon.getResources().getIdentifier(group, "id", "com.android.systemui");
        if (id == 0) return;
        View v = icon;
        while (v != root && v.getParent() instanceof View parent) {
            v = parent;
            if (v.getId() != id) continue;
            Slot slot = new Slot(image, wifi, v);
            NetworkRow row = (NetworkRow) root.getTag(ROW);
            if (row == null) row = new NetworkRow(root);
            row.slots.add(slot);
            icon.setTag(ROW, row);
            if (!row.compact && !wifi && slot.in != null && slot.in.getParent() instanceof View arrows
                    && arrows == MainHook.find(v, "inout_container")) {
                arrows.setVisibility(View.GONE);
                arrows.addOnLayoutChangeListener((a,l,t,r,b,ol,ot,or,ob) -> {
                    if (a.getVisibility() == View.VISIBLE && icon.getTag(ROW) != null) a.setVisibility(View.GONE);
                });
            }
            return;
        }
    }

    static void detach(View icon) {
        if (!(icon.getTag(ROW) instanceof NetworkRow row)) return;
        icon.setTag(ROW, null);
        for (int i = row.slots.size() - 1; i >= 0; i--) {
            if (row.slots.get(i).icon == icon) {
                Slot removed = row.slots.remove(i);
                removed.suppress(false, false);
                removed.render(null, null, false);
            }
        }
        if (row.slots.isEmpty()) {
            if (row.observer.isAlive()) row.observer.removeOnPreDrawListener(row);
            row.root.setTag(ROW, null);
        } else row.onPreDraw();
    }

    // Called after SystemUI computes fresh target positions and before it animates
    // them. The empty SIM stays bound so its real level continues to update.
    static boolean closeGap(ViewGroup container) {
        if (container.getLayoutDirection() != View.LAYOUT_DIRECTION_LTR) return false;
        for (int i = 0; i < container.getChildCount(); i++) {
            View empty = container.getChildAt(i);
            if (empty.getTag(EMPTY_SLOT) != Boolean.TRUE || empty.getWidth() == 0) continue;
            Object blank = state(container, empty);
            if (blank == null || XposedHelpers.getIntField(blank, "visibleState") != 0) return false;
            float edge = XposedHelpers.getFloatField(blank, "mXTranslation");
            int shift = empty.getWidth() + XposedHelpers.getIntField(container, "mIconSpacing");
            for (int j = 0; j < container.getChildCount(); j++) {
                View child = container.getChildAt(j);
                if (child == empty) continue;
                Object target = state(container, child);
                if (target == null || XposedHelpers.getIntField(target, "visibleState") != 0) continue;
                float x = XposedHelpers.getFloatField(target, "mXTranslation");
                if (x < edge) XposedHelpers.callMethod(target, "setXTranslation", x + shift);
            }
            return true;
        }
        return false;
    }

    private static Object state(ViewGroup container, View child) {
        return XposedHelpers.callStaticMethod(container.getClass(), "getViewStateFromChild", child);
    }

    @Override public boolean onPreDraw() {
        // The split shade has several copies of wifi_signal, some collapsed to 0x0.
        boolean connected = false;
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            if (s.wifi && s.ordinaryWifi()) { connected = true; break; }
        }
        Slot left = null, right = null;
        if (compact) {
            for (int i = 0; i < slots.size(); i++) {
                Slot s = slots.get(i);
                if (s.wifi || !s.canCombine()) continue;
                if (left == null) left = s;
                else if (right == null) right = s;
                else { left = null; break; }
            }
        }
        Slot stack = null, typeSlot = null, blank = null;
        Drawable type = null;
        Integer levels = null;
        if (left != null && right != null && left.combo.getParent() == right.combo.getParent()) {
            long now = SystemClock.uptimeMillis();
            if (now >= nextDataCheck) {
                nextDataCheck = now + 2000;
                try { dataId = SubscriptionManager.getDefaultDataSubscriptionId(); }
                catch (RuntimeException e) { dataId = -1; }
            }
            if (left.combo.getX() > right.combo.getX()) {
                Slot tmp = left; left = right; right = tmp;
            }
            Slot primary = left.subId == dataId ? left : right.subId == dataId ? right : null;
            if (primary != null) {
                Slot other = primary == left ? right : left;
                levels = primary.level() * 5 + other.level();
                if (connected) {
                    stack = right;
                    blank = left;
                } else if (primary.badge instanceof ImageView badge && badge.getVisibility() == View.VISIBLE
                        && badge.getDrawable() != null && !badge.getDrawable().getBounds().isEmpty()) {
                    stack = left;
                    typeSlot = right;
                    type = badge.getDrawable();
                }
            }
        }
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            s.suppress(!s.wifi && (connected || s == stack || s == typeSlot), true);
            if (!s.wifi) s.render(s == stack ? levels : null, s == typeSlot ? type : null, s == blank);
        }
        return true;
    }

    private static final class Slot {
        final ImageView icon;
        final boolean wifi;
        final View badge, in, out, unavailable, subscript;
        final View combo, roaming, hd;
        final int subId;
        boolean badgeSuppressed, arrowsSuppressed;

        Slot(ImageView icon, boolean wifi, View group) {
            this.icon = icon;
            this.wifi = wifi;
            badge = wifi ? null : MainHook.find(group, "mobile_type");
            in = MainHook.find(group, wifi ? "wifi_in" : "mobile_in");
            out = MainHook.find(group, wifi ? "wifi_out" : "mobile_out");
            unavailable = wifi ? MainHook.find(group, "wifi_unavailable") : null;
            subscript = wifi ? MainHook.find(group, "wifi_subscript") : null;
            combo = group.getParent() instanceof View parent ? parent : null;
            roaming = wifi ? null : MainHook.find(group, "mobile_roaming");
            hd = wifi ? null : MainHook.find(group, "vivo_mobile_hd");
            int id = -1;
            if (!wifi && combo != null) {
                try { id = (int) XposedHelpers.callMethod(combo, "getSubId"); }
                catch (Throwable ignored) { /* Keep independent native slots on other builds. */ }
            }
            subId = id;
        }

        int level() { return (int) icon.getTag(MainHook.SIGNAL); }

        boolean canCombine() {
            if (subId < 0 || icon.getTag(MainHook.SIGNAL) == null || icon.getDrawable() == null
                    || icon.getWidth() == 0 || icon.getHeight() == 0
                    || (roaming != null && roaming.getVisibility() == View.VISIBLE)
                    || (hd != null && hd.getVisibility() == View.VISIBLE)) return false;
            for (View v = icon; v != null; v = v.getParent() instanceof View p ? p : null) {
                if (v.getVisibility() != View.VISIBLE) return false;
                if (v == combo) return true;
            }
            return false;
        }

        void render(Integer levels, Drawable type, boolean blank) {
            if (java.util.Objects.equals(icon.getTag(COMBINED), levels) && icon.getTag(TYPE) == type
                    && (icon.getTag(SUPPRESS) == Boolean.TRUE) == blank) return;
            icon.setTag(COMBINED, levels);
            icon.setTag(TYPE, type);
            set(icon, blank);
            if (combo != null && (combo.getTag(EMPTY_SLOT) == Boolean.TRUE) != blank) {
                combo.setTag(EMPTY_SLOT, blank ? Boolean.TRUE : null);
                if (combo.getParent() instanceof View parent) parent.requestLayout();
            }
        }

        boolean ordinaryWifi() {
            if (icon.getTag(MainHook.WIFI) == null || icon.getDrawable() == null
                    || icon.getWidth() == 0 || icon.getHeight() == 0) return false;
            // The split-shade proxy draws the original system_icons subtree even
            // when an ancestor has faded out. Use the actual Wi-Fi slot's state.
            return visibleInWifiSlot(icon) && !visibleInWifiSlot(unavailable)
                    && !visibleInWifiSlot(subscript);
        }

        private static boolean visibleInWifiSlot(View view) {
            for (View v = view; v != null; v = v.getParent() instanceof View p ? p : null) {
                if (v.getVisibility() != View.VISIBLE) return false;
                if (WIFI_SLOT.equals(v.getClass().getName())) return true;
            }
            return false;
        }

        void suppress(boolean hideBadge, boolean hideArrows) {
            if (hideBadge != badgeSuppressed) {
                badgeSuppressed = hideBadge;
                set(badge, hideBadge);
            }
            if (hideArrows != arrowsSuppressed) {
                arrowsSuppressed = hideArrows;
                set(in, hideArrows);
                set(out, hideArrows);
            }
        }

        private static void set(View view, boolean hide) {
            if (!(view instanceof ImageView)) return;
            view.setTag(SUPPRESS, hide ? Boolean.TRUE : null);
            view.invalidate();
        }
    }
}
