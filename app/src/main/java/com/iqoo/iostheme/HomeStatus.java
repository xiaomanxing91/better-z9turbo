package com.iqoo.iostheme;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import de.robv.android.xposed.XposedHelpers;

/** Put the single iOS-style privacy/focus state beside the home clock. */
final class HomeStatus {
    static final int BOUND = 0x1f00a010;
    private final TextView clock;
    private final ViewGroup icons;
    private boolean active;
    private View selected;
    boolean pending;

    static void bind(View root, TextView clock) {
        ViewGroup icons = MainHook.find(root, "statusIcons") instanceof ViewGroup g ? g : null;
        if (icons == null) return;
        HomeStatus status = new HomeStatus(clock, icons);
        root.setTag(BOUND, status);
        clock.setTag(BOUND, status);
        icons.setTag(BOUND, status);
    }

    private HomeStatus(TextView clock, ViewGroup icons) { this.clock = clock; this.icons = icons; }

    void refreshSlots() {
        for (int i = 0; i < icons.getChildCount(); i++) icons.getChildAt(i).invalidate();
        icons.requestLayout();
    }

    private static int priority(StatusGlyph glyph) {
        return switch (glyph) {
            // Only the location controller can select LOCATION. Its slot may be stale.
            case LOCATION -> 0;
            case MOON, SLEEP, READ, SPORT, WORK, PERSON, STUDY, MEDITATE -> 3;
            case SILENT, VIBRATE -> 2;
            default -> 0;
        };
    }

    StatusGlyph update(boolean locating) {
        StatusGlyph glyph = locating ? StatusGlyph.LOCATION : null;
        View selectedNext = null;
        int best = locating ? 4 : 0;
        // Preserve the active mode icon while the status container transiently
        // changes child visibility/width during a notification animation.
        if (glyph == null && selected != null && icons.indexOfChild(selected) >= 0
                && "com.android.systemui.statusbar.StatusBarIconView".equals(selected.getClass().getName())
                && rawVisible(selected)) {
            StatusGlyph current = MainHook.glyphOf(selected);
            if (current != null && priority(current) > best && eligible(selected, current)) {
                glyph = current;
                selectedNext = selected;
                best = priority(current);
            }
        }
        for (int i = 0; i < icons.getChildCount() && best < 4; i++) {
            View child = icons.getChildAt(i);
            if (!"com.android.systemui.statusbar.StatusBarIconView".equals(child.getClass().getName())
                    || child == selected || child.getVisibility() != View.VISIBLE || child.getWidth() <= 0) continue;
            StatusGlyph type = MainHook.glyphOf(child);
            if (type == null || priority(type) <= best || !eligible(child, type) || !rawVisible(child)) continue;
            glyph = type;
            selectedNext = child;
            best = priority(type);
        }
        if (locating && glyph == StatusGlyph.LOCATION) {
            for (int i = 0; i < icons.getChildCount(); i++) {
                View child = icons.getChildAt(i);
                if ("com.android.systemui.statusbar.StatusBarIconView".equals(child.getClass().getName())
                        && "location".equals(XposedHelpers.callMethod(child, "getSlot"))) {
                    selectedNext = child;
                    break;
                }
            }
        }
        boolean next = ClockFace.setIndicator(clock, glyph);
        View previousSelected = selected;
        boolean changed = active != next || previousSelected != (next ? selectedNext : null);
        active = next;
        selected = next ? selectedNext : null;
        if (!changed) return active ? glyph : null;
        for (int i = 0; i < icons.getChildCount(); i++) icons.getChildAt(i).invalidate();
        if (previousSelected != selected) icons.requestLayout();
        return active ? glyph : null;
    }

    private static boolean eligible(View icon, StatusGlyph glyph) {
        // Managed profile and work focus can share a glyph. Never fold the former.
        return glyph != StatusGlyph.WORK || "zen".equals(XposedHelpers.callMethod(icon, "getSlot"));
    }

    private static boolean rawVisible(View icon) {
        Object state = XposedHelpers.getObjectField(icon, "mIcon");
        return state != null && XposedHelpers.getBooleanField(state, "visible");
    }

    static boolean moved(View icon) {
        if (!(icon.getParent() instanceof View parent) || !(parent.getTag(BOUND) instanceof HomeStatus status)) return false;
        return status.active && status.selected == icon;
    }

}
