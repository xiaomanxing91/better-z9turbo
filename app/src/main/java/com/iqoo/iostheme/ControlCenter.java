package com.iqoo.iostheme;

import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Collections;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Reuses the live OriginOS controls, including their material and input handling. */
final class ControlCenter {
    private static final String PLUGIN = "com.vivo.systemuiplugin";
    private static final String BASE = PLUGIN + ".systemui.";
    private static final String QS = BASE + "vivoqscenter.";
    static final String LABEL = BASE + "qs.tileimpl.VivoQSLabelTextView";
    static final String LAYOUT = QS + "VivoSuperQSTileLayout";
    static final String ICON_VIEW = PLUGIN + ".android.systemui.qs.tileimpl.VivoQSIconViewImpl";
    static final String STATE = "com.android.systemui.plugins.qs.QSTile$State";
    static final String PANEL = QS + "VivoSuperQSPanel";
    static final String EDITOR = QS + "qs.customize.VivoSuperQSCustomizer";
    private static final String SLASH = PLUGIN + ".android.systemui.qs.tileimpl.SlashImageView";
    static final String TILE = BASE + "qs.tileimpl.VivoSuperQSTileViewImpl";
    private static final String TILE_BG = BASE + "qs.tileimpl.VivoSuperQSTileBg";
    static final int GROUP_BG = 0x1f00a037;
    private static final String CONNECT_GROUP = QS + "view.VivoSuperQSConnectGroupViewImpl";
    private static final String RING_GROUP = QS + "view.VivoSuperQSRingVibrateViewImpl";
    private static final String FIXED = QS + "VivoSuperQSFixTileLayout";
    private static final String CUSTOM = QS + "VivoSuperQSCustomTileLayout";
    private static final int CONNECTION = 0x1f00a012;
    static final int ICON = 0x1f00a013;
    private static final int LIVE = 0x1f00a014;
    private static final int RING = 0x1f00a015;
    private static final int HIDE_LABEL = 0x1f00a036;
    private static final Rect EMPTY = new Rect();

    static String apply(ViewGroup grid) {
        boolean live = grid.getWidth() > 0 && liveGrid(grid);
        boolean modeChanged = (grid.getTag(LIVE) == Boolean.TRUE) != live;
        if (modeChanged) grid.setTag(LIVE, live ? Boolean.TRUE : null);
        // The grid can survive a complete replacement of its children.
        if (live || modeChanged) updateExistingIcons(grid, live, modeChanged);
        String type = grid.getClass().getName();
        if (FIXED.equals(type)) {
            View connection = direct(grid, CONNECT_GROUP);
            ConnectionCard panel = null;
            boolean connected = false;
            if (connection instanceof ViewGroup card && child(card, "root_view") instanceof RelativeLayout root) {
                if (live && root.getTag(CONNECTION) == null) {
                    root.setTag(CONNECTION, new ConnectionCard(root, card, grid));
                }
                connected = arrangeConnections(root);
                if (root.getTag(CONNECTION) instanceof ConnectionCard existing) panel = existing;
            }
            arrangeRing(grid, live);
            View media = child(grid, "mix_music_container");
            ControlPages.bind(grid, live, panel, media);
            if (!live) return null;
            markMedia(grid);
            boolean arranged = sliders(grid);
            if (connected) return "shade connectivity arranged";
            if (arranged) return "shade sliders arranged";
        }
        if (CUSTOM.equals(type)) {
            boolean packed = live && compact(grid);
            applyLabels(grid, live);
            if (packed) return "shade grid compacted";
        }
        return null;
    }

    private static void applyLabels(ViewGroup grid, boolean live) {
        for (int i = 0; i < grid.getChildCount(); i++) {
            View tile = grid.getChildAt(i);
            if (!(tile instanceof ViewGroup group) || !TILE.equals(tile.getClass().getName())) continue;
            View label = group.getChildCount() > 1 && named(group.getChildAt(1), "tile_label")
                    ? group.getChildAt(1) : child(tile, "tile_label");
            if (label != null) clipLabel(label, live);
        }
    }

    // Native press animations scale the whole tile, exposing text below the
    // circle. Clip just the label, independent of alpha, preserving TalkBack.
    private static void clipLabel(View label, boolean hide) {
        if (hide) {
            if (label.getTag(HIDE_LABEL) == null) {
                Rect original = label.getClipBounds();
                label.setTag(HIDE_LABEL, original == null ? Boolean.TRUE : original);
            }
            label.setClipBounds(EMPTY);
        } else if (label.getTag(HIDE_LABEL) != null) {
            Object saved = label.getTag(HIDE_LABEL);
            label.setClipBounds(saved instanceof Rect rect ? rect : null);
            label.setTag(HIDE_LABEL, null);
        }
    }

    static boolean iconOnly(View tile) {
        if (tile instanceof ViewGroup group && group.getChildCount() > 1
                && group.getChildAt(1).getTag(HIDE_LABEL) != null) return true;
        for (View v = tile; v != null; v = v.getParent() instanceof View p ? p : null) {
            if (v.getTag(CONNECTION) instanceof ConnectionCard card) return card.arranged;
            if (v.getTag(LIVE) == Boolean.TRUE) break;
        }
        return false;
    }

    private static boolean arrangeConnections(RelativeLayout root) {
        if (root.getTag(CONNECTION) instanceof ConnectionCard panel) {
            try { panel.apply(); }
            catch (Throwable t) {
                panel.reset();
                if (!panel.failed) XposedBridge.log("iQOO ControlCenter: stock connections restored ("
                        + t.getClass().getSimpleName() + ")");
                panel.failed = true;
            }
            return panel.arranged;
        }
        return false;
    }

    static boolean liveGrid(View grid) {
        if (!(grid.getParent() instanceof View parent)
                || !(QS + "VivoSuperQSPanelScrollContainer").equals(parent.getClass().getName())
                || !portrait(grid)) return false;
        String type = grid.getClass().getName();
        return (FIXED.equals(type) && named(grid, "vivo_super_fixed_qs_tile_layout")
                || CUSTOM.equals(type) && named(grid, "vivo_super_custom_qs_tile_layout"))
                && ControlPages.liveGrid(grid, XposedHelpers.getBooleanField(grid, "mIsCustomizing"));
    }

    static boolean portrait(View view) {
        return view.getLayoutDirection() == View.LAYOUT_DIRECTION_LTR
                && view.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
    }

    static View child(View root, String name) {
        int id = root.getResources().getIdentifier(name, "id", PLUGIN);
        return id == 0 ? null : root.findViewById(id);
    }

    private static View direct(View root, String type) {
        if (!(root instanceof ViewGroup group)) return null;
        for (int i = 0; i < group.getChildCount(); i++)
            if (group.getChildAt(i).getClass().getName().equals(type))
                return group.getChildAt(i);
        return null;
    }

    private record TileIcon(ControlSymbol symbol, int state, boolean fixed, int tint, boolean editing) { }

    static boolean refreshAfterEdit(View panel) {
        View fixed = child(panel, "vivo_super_fixed_qs_tile_layout");
        if (fixed == null || !(fixed.getParent() instanceof ViewGroup parent) || !liveGrid(fixed)) return false;
        boolean ready = true;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View grid = parent.getChildAt(i);
            if (!(grid instanceof ViewGroup group) || !(grid == fixed || CUSTOM.equals(grid.getClass().getName()))) continue;
            if (!liveGrid(grid) || grid.getWidth() == 0) { ready = false; continue; }
            grid.setTag(LIVE, Boolean.TRUE);
            if (grid != fixed) applyLabels(group, true);
            updateExistingIcons(grid, true, true);
        }
        if (ready) parent.requestLayout();
        return ready;
    }

    private static void updateExistingIcons(View view, boolean live, boolean redraw) {
        if (view instanceof ImageView image && SLASH.equals(image.getClass().getName())) {
            if (live && image.getParent() instanceof View owner
                    && ICON_VIEW.equals(owner.getClass().getName())) {
                // The plugin may have populated the tile before our ClassLoader hook was installed.
                Object state = XposedHelpers.getObjectField(owner, "mFullState");
                // mFullState is only the pending animation state on OriginOS 6.
                for (View v = owner; state == null && v.getParent() instanceof View parent; ) {
                    v = parent;
                    if (v.getTag(LIVE) == Boolean.TRUE) break;
                    if (TILE.equals(v.getClass().getName())) {
                        state = XposedHelpers.getObjectField(v, "mQSTileState");
                        break;
                    }
                }
                if (state != null) cacheTileIcon(owner, image, state);
            }
            if (redraw) image.invalidate();
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) updateExistingIcons(group.getChildAt(i), live, redraw);
        }
    }

    static void cacheTileIcon(View owner, ImageView image, Object state) {
        boolean editing = XposedHelpers.getBooleanField(owner, "mIsCustomizer");
        if (!editing && (!SLASH.equals(image.getClass().getName()) || !XposedHelpers.getBooleanField(owner, "mIsSuper")
                || XposedHelpers.getBooleanField(owner, "mIsDetailTile"))) {
            if (image.getTag(ICON) instanceof TileIcon cached && !cached.fixed) image.setTag(ICON, null);
            return;
        }
        String spec = (String) XposedHelpers.getObjectField(owner, "mIconSpec");
        ControlSymbol symbol = ControlSymbol.forSpec(spec);
        if (!ControlSymbol.nativeIcon(spec) && state != null && (symbol == null || symbol == ControlSymbol.PERFORMANCE)) try {
            String stateSpec = (String) XposedHelpers.getObjectField(state, "spec");
            if (symbol == null || ControlSymbol.nativeIcon(stateSpec)) symbol = ControlSymbol.forSpec(stateSpec);
        } catch (RuntimeException | LinkageError ignored) {}
        TileIcon next = symbol == null || state == null || XposedHelpers.getBooleanField(state, "disabledByPolicy")
                ? null : new TileIcon(symbol, XposedHelpers.getIntField(state, "state"), false, stateTint(state), editing);
        if (next == null ? image.getTag(ICON) != null : !next.equals(image.getTag(ICON))) {
            image.setTag(ICON, next);
            image.invalidate();
        }
    }

    private static int stateTint(Object state) {
        // The editor can return a Drawable tinted directly via setTint(), which
        // leaves ImageView.getImageTintList() and getColorFilter() empty.
        try {
            Object view = XposedHelpers.getObjectField(state, "tileViewState");
            Object icon = view == null ? null : XposedHelpers.getObjectField(view, "iconState");
            if (icon != null && XposedHelpers.getBooleanField(icon, "useTint"))
                return XposedHelpers.getIntField(icon, "iconTintColor");
        } catch (RuntimeException | LinkageError ignored) { }
        return Color.TRANSPARENT;
    }

    static boolean drawTileIcon(ImageView image, Canvas canvas, Paint paint, Path path) {
        if (!(image.getTag(ICON) instanceof TileIcon icon) || image.getDrawable() == null)
            return false;
        View view = image;
        boolean inGrid = false;
        ConnectionCard conn = null;
        for (int i = 0; i < 18 && view != null; i++) {
            if (view.getTag(CONNECTION) instanceof ConnectionCard panel) conn = panel;
            if (view.getTag(LIVE) == Boolean.TRUE || EDITOR.equals(view.getClass().getName())) {
                inGrid = true;
                break;
            }
            view = view.getParent() instanceof View parent ? parent : null;
        }
        if ((!inGrid && !icon.editing) || !portrait(image) || (conn != null && !conn.arranged)) return false;
        ControlSymbol symbol = icon.symbol;
        if (symbol == ControlSymbol.PLAY) {
            // The player supplies the current button label along with the native drawable.
            // If it doesn't, leave the playing state to the native drawable.
            symbol = playState(image);
            if (symbol == null) return false;
        }
        ColorStateList tint = image.getImageTintList();
        // Follow the native state tint, including intermediate frames. Some tiles
        // use a color filter instead of a tint list.
        android.graphics.ColorFilter filter = image.getColorFilter();
        if (filter == null) filter = image.getDrawable().getColorFilter();
        int color = filter != null ? Color.WHITE : tint != null ? tint.getColorForState(image.getDrawableState(), tint.getDefaultColor())
                : icon.fixed || Color.alpha(icon.tint) == 0 ? Color.WHITE : icon.tint;
        int alpha = Color.alpha(color) * image.getImageAlpha() / 255;
        if (icon.state == 0 && !icon.editing) alpha = Math.min(alpha, 110);
        int edge = Math.min(image.getWidth(), image.getHeight());
        float ratio = switch (symbol) {
            case PREVIOUS, NEXT -> .78f;
            case PLAY, PAUSE -> .88f;
            case ADD -> .92f;
            case AIRPLAY -> .72f;
            default -> conn != null && !icon.fixed ? (edge < conn.d * .8f ? .74f : .44f) : .53f;
        };
        if (edge <= 0 || alpha == 0) return false;
        float cx = image.getWidth() * .5f, cy = image.getHeight() * .5f;
        if (symbol == ControlSymbol.WIFI && conn != null && conn.wifiFrame != null) {
            // The labelled tile and its icon can have independent press transforms.
            // Map the actual circle centre into the icon's local drawing coordinates.
            View base = conn.wifiBase != null && conn.wifiBase.getWidth() > 0 ? conn.wifiBase : conn.wifiFrame;
            if (image.isAttachedToWindow() && base.isAttachedToWindow()) {
                android.graphics.Matrix map = conn.wifiMap;
                map.reset();
                base.transformMatrixToGlobal(map);
                image.transformMatrixToLocal(map);
                float[] center = conn.wifiCenter;
                center[0] = base.getWidth() * .5f;
                center[1] = base.getHeight() * .5f;
                map.mapPoints(center);
                if (center[0] >= 0 && center[0] <= image.getWidth() && center[1] >= 0 && center[1] <= image.getHeight()) {
                    cx = center[0]; cy = center[1];
                }
            }
        }
        android.graphics.ColorFilter previous = paint.getColorFilter();
        try {
            paint.setColorFilter(symbol == ControlSymbol.BATTERY && icon.state == 2 ? null : filter);
            symbol.paint(canvas, paint, path, cx, cy,
                    edge * ratio, (color & 0xffffff) | alpha << 24, icon.state == 2);
        } finally { paint.setColorFilter(previous); }
        return true;
    }

    private static ControlSymbol playState(ImageView image) {
        CharSequence label = image.getContentDescription();
        if (label == null) return null;
        String text = label.toString().toLowerCase(java.util.Locale.ROOT);
        if (text.contains("暂停") || text.contains("暫停") || text.contains("pause")) return ControlSymbol.PAUSE;
        if (text.equals("播放") || text.equals("play") || text.equals("继续播放") || text.equals("resume"))
            return ControlSymbol.PLAY;
        return null;
    }

    private static void markMedia(ViewGroup grid) {
        // IDs in the music plugin are resolved from the actual view Resources.
        View media = child(grid, "mix_music_container");
        if (media != null) markMediaChildren(media);
    }

    private static void markMediaChildren(View view) {
        if (view instanceof ImageView image) {
            if (named(view, "ib_prev_song")) markIcon(image, ControlSymbol.PREVIOUS);
            else if (named(view, "ib_play_pause")) markIcon(image, ControlSymbol.PLAY);
            else if (named(view, "ib_next_song")) markIcon(image, ControlSymbol.NEXT);
            else if (named(view, "iv_right_icon")) markIcon(image, ControlSymbol.AIRPLAY);
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) markMediaChildren(group.getChildAt(i));
        }
    }

    private static void markIcon(ImageView image, ControlSymbol symbol) {
        if (image.getTag(ICON) == null) { image.setTag(ICON, new TileIcon(symbol, 1, true, Color.WHITE, false)); image.invalidate(); }
    }

    static final class ConnectionCard {
        private static final String[] SPECS = {"vivo_share", "bluetooth", "hotspot"};
        final RelativeLayout root;
        final ViewGroup card, grid;
        final FrameLayout[] extras = new FrameLayout[SPECS.length];
        final LayoutEdits edits = new LayoutEdits();
        ViewGroup wifi, data, plane, bottom;
        View wifiTile, wifiFrame, dataFrame, planeFrame, divider;
        View wifiLabel, dataLabel, planeLabel;
        ControlPages pages;
        ControlButton more;
        View smallEntry;
        boolean expanded;
        boolean extrasScheduled, arranged, failed;
        int d;
        private final Paint off = new Paint(Paint.ANTI_ALIAS_FLAG);
        private ImageView wifiBase;
        private final android.graphics.Matrix wifiMap = new android.graphics.Matrix();
        private final float[] wifiCenter = new float[2];
        private int offConfig;

        private static ImageView background(View tile) {
            if (tile == null) return null;
            try {
                Object bg = XposedHelpers.getObjectField(tile, "mBg");
                if (bg instanceof ImageView image && TILE_BG.equals(image.getClass().getName())) return image;
            } catch (RuntimeException | LinkageError ignored) { }
            return null;
        }

        private record Base(ConnectionCard owner, View tile) { }

        private void register(View tile) {
            ImageView image = background(tile);
            if (image == null || image.getTag(GROUP_BG) instanceof Base) return;
            image.setTag(GROUP_BG, new Base(this, tile));
            image.invalidate();
        }

        static int state(View tile) {
            if (tile != null) try {
                Object state = XposedHelpers.getObjectField(tile, "mQSTileState");
                if (state != null) return XposedHelpers.getIntField(state, "state");
            } catch (RuntimeException | LinkageError ignored) { }
            return -1;
        }

        static boolean drawBase(ImageView image, Canvas canvas, Object tag) {
            if (!(tag instanceof Base base) || !base.owner.arranged) return false;
            int state = state(base.tile);
            if (state != 0 && state != 1) return false;
            int w = image.getWidth(), h = image.getHeight();
            if (w <= 0 || h <= 0) return false;
            base.owner.drawOff(canvas, w * .5f, h * .5f, Math.min(w,h));
            return true;
        }

        // Replaying a live effect view here also replays its filters and transforms.
        int offColor() {
            int config = root.getResources().getConfiguration().uiMode;
            if (offConfig != config || off.getColor() == Color.BLACK) {
                offConfig = config;
                off.setColor(0x40ededed);
                try {
                    int id = root.getResources().getIdentifier("vivo_qs_tile_inactive_group_inactive_color", "color", PLUGIN);
                    if (id != 0) off.setColor(root.getContext().getColor(id));
                } catch (RuntimeException ignored) { }
            }
            return off.getColor();
        }

        void drawOff(Canvas c, float x, float y, float side) {
            offColor();
            c.drawCircle(x,y,side/2,off);
        }

        View source(int i) {
            if (i == 2) return wifiTile;
            ViewGroup host = switch (i) {
                case 0 -> plane;
                case 1 -> extras[0];
                case 3 -> data;
                case 4 -> extras[1];
                case 5 -> extras[2];
                default -> null;
            };
            return host == null ? null : host.getChildAt(0);
        }

        ConnectionCard(RelativeLayout root, ViewGroup card, ViewGroup grid) {
            this.root = root;
            this.card = card;
            this.grid = grid;
        }

        void apply() {
            if (failed || grid.getTag(LIVE) != Boolean.TRUE || !portrait(root)) { reset(); return; }
            if (!resolve()) { reset(); return; }
            int w = root.getWidth();
            d = wifiFrame.getWidth();
            ConnectionGeometry positions = ConnectionGeometry.of(w, root.getHeight(), d);
            if (positions == null || plane.getMeasuredWidth() != d || data.getMeasuredWidth() != d
                    || wifi.getMeasuredWidth() != w || bottom.getWidth() != w || bottom.getHeight() != root.getHeight()) {
                reset(); return;
            }
            if (!extrasScheduled) {
                extrasScheduled = true;
                root.post(this::addNativeButtons);
            }
            if (!arranged) {
                wifiBase = background(wifiTile);
                for (int i = 0; i <= 5; i++) register(source(i));
            }
            int left = positions.left(), right = positions.right(), lower = positions.lower(), upper = positions.upper();
            var open = ConnectionGeometry.expanded(w, root.getHeight());
            int insetX = 0, insetY = 0;
            for (View v = wifiFrame; v != wifiTile; v = (View) v.getParent()) {
                insetX += v.getLeft(); insetY += v.getTop();
            }
            edits.bounds(wifi, expanded ? open.x(2) : left, expanded ? open.y(2) : lower, d, d);
            edits.scale(wifi, expanded ? (float) open.side() / d : 1f);
            // Clip the row at the circle; do not resize the original clickable tile.
            edits.bounds(wifiTile, -insetX, -insetY, wifiTile.getMeasuredWidth(), wifiTile.getMeasuredHeight());
            int bx = bottom.getLeft(), by = bottom.getTop();
            edits.bounds(plane, (expanded ? open.x(0) : left) - bx, (expanded ? open.y(0) : upper) - by, d, d);
            edits.scale(plane, expanded ? (float) open.side() / d : 1f);
            edits.center(planeFrame, d);
            edits.center(dataFrame, d);
            int mini = positions.small();
            edits.bounds(data, (expanded ? open.x(3) : right) - bx, (expanded ? open.y(3) : lower) - by, d, d);
            edits.scale(data, (float) (expanded ? open.side() : mini) / d);
            if (expanded) {
                place(0, open.x(1) - bx, open.y(1) - by, open.side());
                place(1, open.x(4) - bx, open.y(4) - by, open.side());
                place(2, open.x(5) - bx, open.y(5) - by, open.side());
            } else {
                place(0, right - bx, upper - by, d);
                place(1, positions.farSmall() - bx, lower - by, mini);
                place(2, right - bx, positions.lowerSmall() - by, mini);
            }
            if (more != null && smallEntry != null) {
                edits.bounds(more, positions.farSmall() - bx, positions.lowerSmall() - by, mini, mini);
                edits.bounds(smallEntry, right - bx, lower - by, d, d);
                more.setVisibility(expanded ? View.INVISIBLE : View.VISIBLE);
                smallEntry.setVisibility(expanded ? View.INVISIBLE : View.VISIBLE);
                // In the compact state accessibility also resolves the four circles as one entry.
                for (View v : new View[]{data, extras[1], extras[2]}) if (v != null)
                    edits.accessibility(v, expanded ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                            : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            }
            edits.quiet(wifiLabel); edits.quiet(dataLabel); edits.quiet(planeLabel); edits.quiet(divider);
            if (!arranged) root.invalidate();
            arranged = true;
        }

        private boolean resolve() {
            if (!(child(root, "wifi_container") instanceof FrameLayout w)
                    || !(child(root, "bottom_layout") instanceof FrameLayout b)
                    || !(child(b, "cellular_container") instanceof FrameLayout c)
                    || !(child(b, "offline_container") instanceof FrameLayout a)
                    || w.getChildCount() != 1 || c.getChildCount() != 1 || a.getChildCount() != 1) return false;
            if (wifiTile == w.getChildAt(0) && wifiFrame != null && wifiFrame.isAttachedToWindow()
                    && dataFrame != null && planeFrame != null
                    && dataFrame.isAttachedToWindow() && planeFrame.isAttachedToWindow()) return true;
            if (arranged) reset();
            wifi = w; bottom = b; data = c; plane = a;
            wifiTile = w.getChildAt(0);
            wifiFrame = child(wifiTile, "super_qs_tile_frame");
            dataFrame = child(c.getChildAt(0), "super_qs_tile_frame");
            planeFrame = child(a.getChildAt(0), "super_qs_tile_frame");
            wifiLabel = child(wifiTile, "super_qs_tile_name");
            dataLabel = child(c, "super_qs_tile_name");
            planeLabel = child(a, "super_qs_tile_name");
            divider = child(root, "divider");
            return wifiFrame != null && dataFrame != null && planeFrame != null;
        }

        private static boolean usable(FrameLayout frame) {
            if (frame == null || frame.getChildCount() != 1) return false;
            View tile = frame.getChildAt(0);
            return tile.getMeasuredWidth() > 0 && tile.getMeasuredHeight() >= tile.getMeasuredWidth();
        }

        private void place(int index, int left, int top, int side) {
            FrameLayout frame = extras[index];
            if (!usable(frame)) return;
            View tile = frame.getChildAt(0);
            int size = tile.getMeasuredWidth();
            edits.bounds(frame, left, top, size, size);
            edits.scale(frame, (float) side / size);
            hideTileLabels(tile);
            frame.setVisibility(View.VISIBLE);
        }

        private void hideTileLabels(View tile) {
            if (tile instanceof TextView text) {
                edits.quiet(text);
                edits.accessibility(text, View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            } else if (tile instanceof ViewGroup group) {
                for (int i = 0; i < group.getChildCount(); i++) hideTileLabels(group.getChildAt(i));
            }
        }

        boolean ready() { return arranged && smallEntry != null; }

        void expand(boolean open) {
            if (expanded != open) {
                expanded = open;
                arrangeConnections(root);
            }
        }

        boolean hitsOpenButton(float x, float y) {
            if (!expanded) return false;
            if (ControlPages.hitCircle(wifi, x, y) || ControlPages.hitCircle(plane, x, y)
                    || ControlPages.hitCircle(data, x, y)) return true;
            for (FrameLayout frame : extras) if (usable(frame) && ControlPages.hitCircle(frame, x, y)) return true;
            return false;
        }

        private void addNativeButtons() {
            if (!root.isAttachedToWindow() || !arranged || grid.getTag(LIVE) != Boolean.TRUE) {
                extrasScheduled = false;
                return;
            }
            for (int i = 0; i < SPECS.length; i++) {
                try {
                    extras[i] = addNativeButton(SPECS[i]);
                    if (extras[i] != null) register(extras[i].getChildAt(0));
                }
                catch (Throwable t) { XposedBridge.log("iQOO ControlCenter: omitted " + SPECS[i] + " ("
                        + t.getClass().getSimpleName() + ")"); }
            }
            try {
                // Added last so touches and long presses can never reach the compact switches.
                more = new ControlButton(root.getContext(), ControlSymbol.MORE);
                more.setGroup(this);
                more.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                more.setVisibility(View.INVISIBLE);
                bottom.addView(more, new FrameLayout.LayoutParams(1, 1));
                smallEntry = new View(root.getContext());
                smallEntry.setContentDescription("展开连接控制");
                smallEntry.setFocusable(true);
                smallEntry.setVisibility(View.INVISIBLE);
                smallEntry.setOnClickListener(v -> { if (pages != null) pages.select(ControlPages.CONNECTIONS, true); });
                bottom.addView(smallEntry, new FrameLayout.LayoutParams(1, 1));
                root.requestLayout();
            } catch (RuntimeException e) {
                failed = true;
                reset();
                XposedBridge.log("iQOO ControlCenter: expand entry unavailable (" + e.getClass().getSimpleName() + ")");
            }
        }

        private final java.util.Map<String, View> layoutSources = new java.util.HashMap<>();

        View layoutSource(String spec) {
            if (!layoutSources.containsKey(spec)) {
                View tile = null;
                try {
                    FrameLayout frame = addNativeButton(spec);
                    if (frame != null) tile = frame.getChildAt(0);
                } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
                layoutSources.put(spec, tile);
            }
            return layoutSources.get(spec);
        }

        private FrameLayout addNativeButton(String spec) {
            Object host = XposedHelpers.getObjectField(card, "mSuperHost");
            List<?> records = (List<?>) XposedHelpers.getObjectField(card, "mRecords");
            int before = records.size();
            FrameLayout frame = new FrameLayout(root.getContext());
            frame.setVisibility(View.INVISIBLE);
            Object tile = XposedHelpers.callMethod(host, "createTile", spec);
            if (tile == null) return null;
            boolean added = false;
            try {
                if (!Boolean.TRUE.equals(XposedHelpers.callMethod(tile, "isAvailable"))) return null;
                // Use the same registration and listening lifecycle as the three stock controls.
                // The final argument false requests a regular round tile without an inline label.
                XposedHelpers.callMethod(card, "addSuperTile", tile, false, frame, false);
                if (records.size() != before + 1 || frame.getChildCount() != 1
                        || !TILE.equals(frame.getChildAt(0).getClass().getName())) return null;
                frame.getChildAt(0).setId(View.generateViewId());
                bottom.addView(frame, new FrameLayout.LayoutParams(-2, -2));
                added = true;
                return frame;
            } finally {
                if (!added) {
                    if (records.size() == before + 1) records.remove(before);
                    XposedHelpers.callMethod(tile, "destroy");
                }
            }
        }

        void reset() {
            if (!arranged && edits.empty()) return;
            arranged = false;
            expanded = false;
            for (FrameLayout frame : extras) if (frame != null) frame.setVisibility(View.INVISIBLE);
            if (more != null) more.setVisibility(View.INVISIBLE);
            if (smallEntry != null) smallEntry.setVisibility(View.INVISIBLE);
            edits.restore();
            root.requestLayout();
        }
    }

    /** Save only properties we change; track new stock bounds if the parent lays out again. */
    private static final class LayoutEdits {
        final IdentityHashMap<View, Rect> original = new IdentityHashMap<>(), written = new IdentityHashMap<>();
        final IdentityHashMap<View, float[]> offsets = new IdentityHashMap<>(), scales = new IdentityHashMap<>();
        final IdentityHashMap<View, Float> alphas = new IdentityHashMap<>();
        final IdentityHashMap<View, Integer> accessibility = new IdentityHashMap<>();

        boolean empty() {
            return original.isEmpty() && offsets.isEmpty() && scales.isEmpty() && alphas.isEmpty() && accessibility.isEmpty();
        }

        void bounds(View view, int x, int y, int w, int h) {
            if (view.getLeft() == x && view.getTop() == y && view.getWidth() == w && view.getHeight() == h) return;
            Rect last = written.get(view);
            if (!matches(last, view))
                original.put(view, new Rect(view.getLeft(), view.getTop(), view.getRight(), view.getBottom()));
            if (last == null) { last = new Rect(); written.put(view, last); }
            last.set(x, y, x + w, y + h);
            view.setLeftTopRightBottom(last.left, last.top, last.right, last.bottom);
        }

        void offset(View view, float x, float y) {
            if (view.getTranslationX() == x && view.getTranslationY() == y) return;
            if (!offsets.containsKey(view)) offsets.put(view, new float[]{view.getTranslationX(), view.getTranslationY()});
            view.setTranslationX(x); view.setTranslationY(y);
        }

        void center(View frame, int side) {
            offset(frame, (side - frame.getWidth()) * .5f - frame.getLeft(),
                    (side - frame.getHeight()) * .5f - frame.getTop());
        }

        void scale(View view, float value) {
            if (view.getScaleX() == value && view.getScaleY() == value) return;
            if (!scales.containsKey(view)) scales.put(view,
                    new float[]{view.getScaleX(), view.getScaleY(), view.getPivotX(), view.getPivotY(),
                            view.isPivotSet() ? 1f : 0f});
            view.setPivotX(0); view.setPivotY(0); view.setScaleX(value); view.setScaleY(value);
        }

        void quiet(View view) {
            if (view == null || view.getAlpha() == 0f) return;
            if (!alphas.containsKey(view)) alphas.put(view, view.getAlpha());
            view.setAlpha(0f);
        }

        void accessibility(View view, int value) {
            if (view.getImportantForAccessibility() == value) return;
            accessibility.putIfAbsent(view, view.getImportantForAccessibility());
            view.setImportantForAccessibility(value);
        }

        void restore() {
            original.forEach((view, rect) -> {
                Rect last = written.get(view);
                if (matches(last, view))
                    view.setLeftTopRightBottom(rect.left, rect.top, rect.right, rect.bottom);
            });
            offsets.forEach((view, xy) -> { view.setTranslationX(xy[0]); view.setTranslationY(xy[1]); });
            scales.forEach((view, value) -> {
                view.setScaleX(value[0]); view.setScaleY(value[1]);
                if (value[4] == 0) view.resetPivot();
                else { view.setPivotX(value[2]); view.setPivotY(value[3]); }
            });
            alphas.forEach(View::setAlpha);
            accessibility.forEach(View::setImportantForAccessibility);
            original.clear(); written.clear(); offsets.clear(); scales.clear(); alphas.clear();
            accessibility.clear();
        }

        private static boolean matches(Rect rect, View view) {
            return rect != null && rect.left == view.getLeft() && rect.top == view.getTop()
                    && rect.right == view.getRight() && rect.bottom == view.getBottom();
        }
    }

    static boolean activeSaver(View tile) {
        try {
            Object state = XposedHelpers.getObjectField(tile, "mQSTileState");
            if (state == null || XposedHelpers.getIntField(state, "state") != 2
                    || XposedHelpers.getBooleanField(state, "disabledByPolicy")) return false;
            View icon = tile.findViewById(android.R.id.icon);
            if (icon != null && icon.getParent() instanceof View owner && ICON_VIEW.equals(owner.getClass().getName()))
                return "lower_power_mode".equals(XposedHelpers.getObjectField(owner, "mIconSpec"));
            return "lower_power_mode".equals(XposedHelpers.getObjectField(state, "spec"));
        } catch (RuntimeException | LinkageError ignored) { return false; }
    }

    static boolean isRingTile(View tile) {
        for (View v=tile; v!=null; v=v.getParent() instanceof View p ? p : null) {
            if (RING_GROUP.equals(v.getClass().getName())) return true;
        }
        return false;
    }

    private static void arrangeRing(ViewGroup grid, boolean live) {
        View ring = direct(grid, RING_GROUP);
        if (ring == null) return;
        LayoutEdits edits = (LayoutEdits) ring.getTag(RING);
        View left = child(ring, "vibrate_container"), right = child(ring, "silent_container");
        View a = direct(left, TILE), b = direct(right, TILE);
        int side = ring.getHeight();
        if (!live || side <= 0 || ring.getWidth() < side * 2 || a == null || b == null
                || a.getWidth() <= 0 || a.getWidth() != b.getWidth() || a.getWidth() > side
                || !(left.getParent() instanceof View line) || line != right.getParent()
                || !(line.getParent() instanceof ViewGroup frame) || frame.getChildCount() != 2
                || !(frame.getChildAt(0) instanceof ImageView backdrop)) {
            if (edits != null) edits.restore();
            return;
        }
        if (edits == null) { edits = new LayoutEdits(); ring.setTag(RING, edits); }
        edits.quiet(backdrop);
        edits.quiet(child(ring, "tile_group_line_1"));
        // OriginOS animates each tile's scale back to 1 on release. Size the
        // containers instead so the visible bounds and hit areas stay aligned.
        int nativeSide = a.getWidth();
        edits.bounds(left, 0, 0, nativeSide, nativeSide);
        edits.bounds(right, line.getWidth() - side, 0, nativeSide, nativeSide);
        edits.offset(a, -a.getLeft(), -a.getTop());
        edits.offset(b, -b.getLeft(), -b.getTop());
        edits.scale(left, (float) side / nativeSide);
        edits.scale(right, (float) side / nativeSide);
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

    // This ROM lays out the fixed row in reverse record order. During detail
    // transitions the slider child can disappear, but the tile spec stays put.
    // Only change the order for the synchronous native layout call.
    static final class SliderOrder {
        private final List<?> records;
        private final int index;
        private final Object light, volume;

        private SliderOrder(List<?> records, int index) {
            this.records = records;
            this.index = index;
            light = records.get(index);
            volume = records.get(index + 1);
        }

        static SliderOrder begin(ViewGroup grid) {
            if (!FIXED.equals(grid.getClass().getName()) || !liveGrid(grid)) return null;
            if (!(XposedHelpers.callMethod(grid, "getTileRecords") instanceof List<?> records)) return null;
            for (int i = 0; i + 1 < records.size(); i++) {
                if (!"light_seek_bar".equals(spec(records.get(i)))
                        || !"volume_seek_bar".equals(spec(records.get(i + 1)))) continue;
                SliderOrder change = new SliderOrder(records, i);
                Collections.swap(records, i, i + 1);
                return change;
            }
            return null;
        }

        private static Object spec(Object record) {
            Object tile = XposedHelpers.getObjectField(record, "tile");
            return tile == null ? null : XposedHelpers.callMethod(tile, "getTileSpec");
        }

        void restore() {
            if (index + 1 < records.size() && records.get(index) == volume && records.get(index + 1) == light)
                Collections.swap(records, index, index + 1);
        }
    }

    // Compatibility fallback for builds without the fixed-row record API.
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
