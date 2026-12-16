package com.iqoo.iostheme;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;

/** Only adjust the plugin's portrait panel after it has laid out the real controls. */
final class ControlCenter {
    private static final String BASE = "com.vivo.systemuiplugin.systemui.";
    private static final String QS = BASE + "vivoqscenter.";
    static final String LABEL = BASE + "qs.tileimpl.VivoQSLabelTextView";
    static final String LAYOUT = QS + "VivoSuperQSTileLayout";
    private static final String TILE = BASE + "qs.tileimpl.VivoSuperQSTileViewImpl";

    static String apply(ViewGroup grid) {
        if (!(grid.getParent() instanceof View parent)
                || !(QS + "VivoSuperQSPanelScrollContainer").equals(parent.getClass().getName())
                || grid.getResources().getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT
                || grid.getLayoutDirection() != View.LAYOUT_DIRECTION_LTR || grid.getWidth() <= 0) return null;
        String type = grid.getClass().getName();
        if ((QS + "VivoSuperQSFixTileLayout").equals(type)
                && named(grid, "vivo_super_fixed_qs_tile_layout") && sliders(grid)) return "shade sliders arranged";
        if ((QS + "VivoSuperQSCustomTileLayout").equals(type)
                && named(grid, "vivo_super_custom_qs_tile_layout") && compact(grid)) return "shade grid compacted";
        return null;
    }

    private static boolean named(View view, String name) {
        if (view.getId() <= 0) return false;
        try { return name.equals(view.getResources().getResourceEntryName(view.getId())); }
        catch (Resources.NotFoundException ignored) { return false; }
    }

    private static boolean contains(View view, String type) {
        if (type.equals(view.getClass().getName())) return true;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++)
                if (contains(group.getChildAt(i), type)) return true;
        }
        return false;
    }

    private static boolean sliders(ViewGroup grid) {
        View brightness = null, volume = null;
        for (int i = 0; i < grid.getChildCount(); i++) {
            View tile = grid.getChildAt(i);
            if (tile.getVisibility() == View.GONE || tile.getHeight() < 2 * tile.getWidth()) continue;
            if (contains(tile, BASE + "qs.brightness.VivoQsBrightnessSlider"))
                brightness = tile;
            if (contains(tile, BASE + "qs.volume.VivoQsVolumeSlider"))
                volume = tile;
        }
        if (brightness == null || volume == null || brightness.getTop() != volume.getTop()
                || brightness.getWidth() != volume.getWidth() || brightness.getHeight() != volume.getHeight()) return false;
        int distance = brightness.getLeft() - volume.getLeft();
        if (Math.abs(distance) < brightness.getWidth()) return false;
        if (distance > 0) {
            brightness.offsetLeftAndRight(-distance);
            volume.offsetLeftAndRight(distance);
        }
        return true;
    }

    private static boolean compact(ViewGroup grid) {
        // Validate the whole grid first. Leave non-square and mixed-size pages alone.
        int size = 0, pitch = 0, row = -1, top = -1;
        for (int i = 0; i < grid.getChildCount(); i++) {
            View tile = grid.getChildAt(i);
            if (tile.getVisibility() == View.GONE) continue;
            if (!TILE.equals(tile.getClass().getName()) || !(tile instanceof ViewGroup group)
                    || group.getChildCount() < 2 || !named(group.getChildAt(1), "tile_label")) return false;
            if (size == 0) {
                size = tile.getWidth();
                pitch = Math.round((grid.getWidth() - size) / 3f);
                if (size <= 0 || pitch < size || pitch > size * 1.7f) return false;
            }
            if (tile.getWidth() != size || group.getChildAt(1).getTop() != size) return false;
            if (tile.getTop() != top) {
                if (tile.getTop() < top) return false;
                top = tile.getTop();
                row++;
            }
            if (Math.abs(tile.getLeft() - Math.round(tile.getLeft() / (float)pitch) * pitch) > 3
                    || top < row * pitch) return false;
        }
        if (row < 0) return false;
        row = top = -1;
        for (int i = 0; i < grid.getChildCount(); i++) {
            View tile = grid.getChildAt(i);
            if (tile.getVisibility() == View.GONE) continue;
            if (top != tile.getTop()) {
                top = tile.getTop();
                row++;
            }
            // Keep the original label and accessibility state. Clip below the circle,
            // shrinking its hit bounds too. Native layout restores bounds on rotation.
            tile.offsetTopAndBottom(row * pitch - top);
            tile.setBottom(tile.getTop() + size);
        }
        return true;
    }
}
