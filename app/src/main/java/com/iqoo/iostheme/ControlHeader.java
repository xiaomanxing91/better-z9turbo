package com.iqoo.iostheme;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import de.robv.android.xposed.XposedHelpers;

import static com.iqoo.iostheme.MainHook.find;

/** Apply offsets to the contents, leaving the two animated row parents to OriginOS. */
final class ControlHeader {
    private static final int INSTALLED = 0x1f00a00d;
    static final int HD = 0x1f00a00e;
    private final ViewGroup root, first, second, rightIcons;
    private final View firstNet, secondNet, meter;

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
    }

    private void install() {
        first.setClipChildren(false);
        second.setClipChildren(false);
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
        for (View view : new View[]{root, first, second, meter, rightIcons, secondNet})
            view.addOnLayoutChangeListener(layout);
        align();
        // Leave the proxy, carrier row parents and battery to the native animator.
    }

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
        float dy = second.getTop() + second.getHeight() / 2f - first.getTop() - first.getHeight() / 2f;
        boolean dual = second.getVisibility() == View.VISIBLE && secondNet.getVisibility() == View.VISIBLE
                && secondNet.getWidth() > 0 && dy > 0 && dy < first.getHeight() * 1.6f
                && root.getLayoutDirection() == View.LAYOUT_DIRECTION_LTR;
        float scale = dual ? .89f : 1f;
        for (View net : new View[]{firstNet, secondNet}) {
            net.setPivotX(0);
            net.setPivotY(net.getHeight() * .5f);
            net.setScaleX(scale);
            net.setScaleY(scale);
        }
        firstNet.setTranslationY(dual ? dy * .07f : 0);
        secondNet.setTranslationY(dual ? -dy * .07f : 0);
        // The proxy status row already has an OriginOS transition. Repositioning
        // it here makes it jump when a child changes visibility mid-transition.
    }
}
