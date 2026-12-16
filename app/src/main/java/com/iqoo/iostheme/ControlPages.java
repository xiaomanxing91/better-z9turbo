package com.iqoo.iostheme;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Matrix;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.util.IdentityHashMap;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Local navigation for the portrait panel. Reuses the actual cards in their original parents. */
final class ControlPages {
    static final int FAVORITES = 0, MUSIC = 1, CONNECTIONS = 2;
    static final String SCROLLER = "com.vivo.systemuiplugin.systemui.vivoqscenter.view.VivoPanelTileLayoutScrollerView";
    private static final int BOUND = 0x1f00a016;
    private final FrameLayout panel;
    private final Chrome chrome;
    private final IdentityHashMap<View, Integer> hidden = new IdentityHashMap<>();
    private ViewGroup grid;
    private View scroller, media, mediaContent, footer, nativeEdit;
    private ControlCenter.ConnectionCard connection;
    private CardTransform transform;
    private ValueAnimator animation;
    private int page, savedY;
    private boolean eligible, closing, outside, outsideTap, showing, opening;
    private boolean editScreen, exiting;
    private float downX, downY;

    private ControlPages(FrameLayout panel) {
        this.panel = panel;
        chrome = new Chrome(panel.getContext());
        chrome.setVisibility(View.GONE);
    }

    static void bind(ViewGroup grid, boolean live, ControlCenter.ConnectionCard connection, View media) {
        FrameLayout panel = panelOf(grid);
        if (panel == null) return;
        if (panel.getTag(BOUND) instanceof ControlPages pages) {
            pages.update(grid, live, connection, media);
        } else if (live) {
            ControlPages pages = new ControlPages(panel);
            panel.setTag(BOUND, pages);
            pages.update(grid, true, connection, media);
            panel.post(pages::attach);
        }
    }

    private static FrameLayout panelOf(View view) {
        for (int i = 0; i < 10 && view != null; i++) {
            if (ControlCenter.PANEL.equals(view.getClass().getName()) && view instanceof FrameLayout panel) return panel;
            view = view.getParent() instanceof View parent ? parent : null;
        }
        return null;
    }

    private static ControlPages of(View view) {
        FrameLayout panel = panelOf(view);
        return panel != null && panel.getTag(BOUND) instanceof ControlPages p ? p : null;
    }

    static void visible(View view, boolean open) {
        ControlPages p = of(view);
        if (p == null) return;
        p.closing = !open;
        if (!open) p.clearPage(false);
        else {
            p.exiting = false;
            p.editScreen = p.shownEditor();
            p.alignHeader();
        }
        p.refreshChrome();
    }

    static void appearing(View view, boolean enter) {
        ControlPages p = of(view);
        if (p == null) return;
        if (enter) {
            visible(view, true);
        } else {
            // Keep the five controls visible for the native exit frames. A reversal
            // can reuse this very same view tree without a hide/show callback.
            p.exiting = true;
            p.chrome.followPanel();
        }
    }

    static void editing(View panel, boolean editing) {
        ControlPages p = of(panel);
        if (p == null) return;
        p.editScreen = editing;
        if (editing) {
            p.clearPage(true);
            p.refreshChrome();
        } else {
            // The native customizer hides its view *after* calling setCustomizing(false).
            panel.post(() -> {
                if (!panel.isAttachedToWindow() || p.editScreen || p.shownEditor()) return;
                if (!p.exiting && panel.isShown()) p.closing = false;
                p.refreshChrome();
                p.alignHeader();
            });
        }
    }

    static boolean keepNativeCardTouch(View scroller) {
        ControlPages p = of(scroller);
        return p != null && p.showing && p.page != FAVORITES;
    }

    static boolean handleTouch(View panel, MotionEvent event) {
        return panel.getTag(BOUND) instanceof ControlPages p && p.filterTouch(event);
    }

    private boolean filterTouch(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            outside = false;
            if (!showing || exiting || chrome.getAlpha() <= .01f) return false;
            float x = event.getRawX(), y = event.getRawY();
            // Treat the whole mini grid as one entry even during the first layout
            // or if a tile's press animation temporarily raises its drawing order.
            opening = page == FAVORITES && connection != null && connection.ready()
                    && hit(connection.smallEntry, x, y, false);
            if (page == FAVORITES && !opening) return false;
            // Let the real tile or media control receive DOWN, MOVE and UP unchanged.
            if (chrome.hits(x, y) || page == CONNECTIONS && connection != null && connection.hitsOpenButton(x, y)
                    || page == MUSIC && hit(activeCard(), x, y, false)) return false;
            outside = true;
            outsideTap = true;
            downX = x; downY = y;
            return true;
        }
        if (!outside) return false;
        if (action == MotionEvent.ACTION_POINTER_DOWN || (action == MotionEvent.ACTION_MOVE
                && Math.hypot(event.getRawX() - downX, event.getRawY() - downY) > chrome.slop)) outsideTap = false;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            outside = false;
            if (action == MotionEvent.ACTION_UP && outsideTap && showing) {
                if (opening && page == FAVORITES && connection != null && connection.ready())
                    connection.smallEntry.performClick();
                else if (!opening) select(FAVORITES, true);
            }
        }
        return true;
    }

    private void update(ViewGroup next, boolean live, ControlCenter.ConnectionCard card, View media) {
        View nextMedia = directChildOf(next, media);
        if (page != FAVORITES && (grid != next || connection != card || this.media != nextMedia || !live)) clearPage(true);
        if (connection != null && connection != card) connection.pages = null;
        grid = next;
        connection = card;
        if (card != null) card.pages = this;
        this.media = nextMedia;
        this.mediaContent = media;
        eligible = live;
        if (grid.getParent() instanceof View scroll && scroll.getParent() instanceof View v
                && SCROLLER.equals(v.getClass().getName())) scroller = v;
        else scroller = null;
        if (page == CONNECTIONS && (connection == null || !connection.ready())) clearPage(true);
        if (shownDetail()) clearPage(true);
        refreshChrome();
        if (transform != null && animation == null) transform.apply(1);
    }

    private boolean shownDetail() {
        if (!(panel.getParent() instanceof View host)) return false;
        View detail = ControlCenter.child(host, "vivo_qs_detail_container");
        return detail != null && detail.isShown();
    }

    private boolean shownEditor() {
        if (!(panel.getParent() instanceof View host)) return false;
        View editor = ControlCenter.child(host, "qs_customize");
        return editor != null && editor.getVisibility() == View.VISIBLE;
    }

    private int cardTop() {
        // Read resting layout bounds, independent of the current drag and spring offsets.
        int y = 0;
        for (View v = grid; v != null; v = v.getParent() instanceof View parent ? parent : null) {
            if (v == panel && y > 0) return y;
            y += v.getTop();
        }
        return Math.round(panel.getWidth() * .35f);
    }

    private void alignHeader() {
        if (eligible && panel.isAttachedToWindow() && ControlCenter.portrait(panel))
            ControlHeader.position(panel.getRootView(), cardTop());
    }

    private static View directChildOf(ViewGroup ancestor, View descendant) {
        for (int i = 0; i < 10 && descendant != null; i++) {
            if (descendant.getParent() == ancestor) return descendant;
            descendant = descendant.getParent() instanceof View p ? p : null;
        }
        return null;
    }

    private void attach() {
        if (!panel.isAttachedToWindow() || chrome.getParent() != null) return;
        try {
            panel.addView(chrome, new FrameLayout.LayoutParams(-1, -1));
            panel.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) { refreshChrome(); }
                @Override public void onViewDetachedFromWindow(View v) { clearPage(false); restoreFooter(); }
            });
            refreshChrome();
        } catch (RuntimeException e) {
            restoreFooter();
            XposedBridge.log("iQOO control pages did not attach: " + e.getClass().getSimpleName());
        }
    }

    private int footerVisibility = -1;

    private void refreshChrome() {
        boolean enable = chrome.getParent() == panel && eligible && !closing && !editScreen && !shownEditor() && !shownDetail()
                && panel.isAttachedToWindow() && scroller != null && ControlCenter.portrait(panel);
        showing = enable;
        if (chrome.getVisibility() != (enable ? View.VISIBLE : View.GONE))
            chrome.setVisibility(enable ? View.VISIBLE : View.GONE);
        if (!enable) {
            if (!eligible || !ControlCenter.portrait(panel)) restoreFooter();
            return;
        }
        View found = ControlCenter.child(panel, "qs_footer_actions_container");
        if (found != footer) {
            restoreFooter();
            footer = found;
            nativeEdit = footer == null ? null : ControlCenter.child(footer, "vivo_icon_edit");
        }
        if (footer != null && footer.getVisibility() == View.VISIBLE) {
            footerVisibility = View.VISIBLE;
            footer.setVisibility(View.INVISIBLE);
        }
        chrome.sync();
        chrome.followPanel();
    }

    private void restoreFooter() {
        if (footer != null && footerVisibility >= 0 && footer.getVisibility() == View.INVISIBLE)
            footer.setVisibility(footerVisibility);
        footerVisibility = -1;
    }

    private View activeCard() {
        return page == MUSIC ? media : page == CONNECTIONS && connection != null ? connection.card : null;
    }

    void select(int next, boolean animate) {
        if ((next != FAVORITES && (!showing || shownDetail())) || next == page || !available(next)) return;
        if (next == FAVORITES) {
            if (animate && transform != null) animateCard(false);
            else clearPage(true);
            return;
        }
        if (page != FAVORITES) clearPage(true);
        try {
            savedY = scroller.getScrollY();
            XposedHelpers.callMethod(scroller, "stopScrollAndFling");
            scroller.scrollTo(0, 0);
            page = next;
            View card = activeCard();
            if (card == null || card.getWidth() <= 0 || !card.isShown()) { clearPage(true); return; }
            transform = new CardTransform(card);
            if (page == CONNECTIONS) connection.expand(true);
            if (page == CONNECTIONS && !connection.expanded) { clearPage(true); return; }
            for (int i = 0; i < grid.getChildCount(); i++) {
                View child = grid.getChildAt(i);
                if (child != card) hide(child);
            }
            if (grid.getParent() instanceof ViewGroup siblings) {
                for (int i = 0; i < siblings.getChildCount(); i++) {
                    View child = siblings.getChildAt(i);
                    if (child != grid) hide(child);
                }
            }
            chrome.sync();
            if (animate) animateCard(true); else transform.apply(1);
        } catch (RuntimeException | LinkageError e) {
            clearPage(true);
            XposedBridge.log("iQOO control page fell back to favorites: " + e.getClass().getSimpleName());
        }
    }

    private boolean available(int next) {
        return next == FAVORITES || next == MUSIC && media != null && (page == CONNECTIONS || media.isShown())
                || next == CONNECTIONS && connection != null && connection.ready();
    }

    private void animateCard(boolean open) {
        stopAnimation();
        if (transform == null) return;
        CardTransform card = transform;
        ValueAnimator next = ValueAnimator.ofFloat(card.progress, open ? 1f : 0f);
        next.setDuration(open ? 215 : 165);
        next.setInterpolator(new DecelerateInterpolator());
        animation = next;
        next.addUpdateListener(value -> card.apply((float) value.getAnimatedValue()));
        next.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animator) {
                if (animation != next) return;
                animation = null;
                if (!open) clearPage(true);
            }
        });
        next.start();
    }

    private void stopAnimation() {
        ValueAnimator current = animation;
        animation = null;
        if (current != null) current.cancel();
    }

    private void hide(View view) {
        if (view.getVisibility() != View.VISIBLE) return;
        hidden.putIfAbsent(view, view.getVisibility());
        view.setVisibility(View.INVISIBLE);
    }

    private void clearPage(boolean restoreScroll) {
        stopAnimation();
        if (transform != null) { transform.restore(); transform = null; }
        if (connection != null) connection.expand(false);
        hidden.forEach((v, visibility) -> {
            if (v.getVisibility() == View.INVISIBLE) v.setVisibility(visibility);
        });
        hidden.clear();
        if (page != FAVORITES && restoreScroll && scroller != null) scroller.scrollTo(0, savedY);
        page = FAVORITES;
        chrome.sync();
    }

    private void openEditor() {
        try {
            clearPage(true);
            XposedHelpers.callMethod(panel, "showEdit", chrome.add);
        } catch (RuntimeException | LinkageError e) { unavailable("暂时无法打开编辑页"); }
    }

    private void powerMenu() {
        try {
            // The same WindowManager command used by Android's power accessibility action.
            Class<?> wm = XposedHelpers.findClass("android.view.WindowManagerGlobal", null);
            Object service = XposedHelpers.callStaticMethod(wm, "getWindowManagerService");
            XposedHelpers.callMethod(service, "showGlobalActions");
        } catch (RuntimeException | LinkageError e) { unavailable("暂时无法打开系统电源菜单"); }
    }

    private void unavailable(String text) { Toast.makeText(panel.getContext(), text, Toast.LENGTH_SHORT).show(); }

    static boolean hitCircle(View view, float x, float y) { return hit(view, x, y, true); }

    private static boolean hit(View view, float x, float y, boolean circle) {
        if (view == null || !view.isShown() || view.getWidth() <= 0 || view.getHeight() <= 0) return false;
        // Screen coordinates include the window offset; the inverse also handles scaled parents.
        int[] screen = new int[2], window = new int[2];
        View decor = view.getRootView();
        decor.getLocationOnScreen(screen); decor.getLocationInWindow(window);
        Matrix inverse = new Matrix();
        view.transformMatrixToLocal(inverse);
        float[] p = {x - screen[0] + window[0], y - screen[1] + window[1]};
        inverse.mapPoints(p);
        if (!circle) return p[0] >= 0 && p[0] < view.getWidth() && p[1] >= 0 && p[1] < view.getHeight();
        float r = .5f * Math.min(view.getWidth(), view.getHeight());
        float dx = p[0] - view.getWidth() * .5f, dy = p[1] - view.getHeight() * .5f;
        return dx * dx + dy * dy <= r * r;
    }

    private final class CardTransform {
        final View card;
        final float x, y, sx, sy, px, py;
        final boolean pivotSet;
        float progress;

        CardTransform(View card) {
            this.card = card;
            x = card.getTranslationX(); y = card.getTranslationY();
            sx = card.getScaleX(); sy = card.getScaleY();
            px = card.getPivotX(); py = card.getPivotY(); pivotSet = card.isPivotSet();
        }

        void apply(float p) {
            progress = p;
            float side = Math.min(grid.getWidth() * .88f, grid.getHeight() * .9f);
            if (side <= 0 || card.getWidth() <= 0 || card.getHeight() <= 0) return;
            float endScale = side / Math.max(card.getWidth(), card.getHeight());
            if (endScale < 1f) endScale = 1f;
            float targetX = (grid.getWidth() - card.getWidth() * endScale) * .5f;
            float targetY = Math.max(0, (grid.getHeight() - card.getHeight() * endScale) * .42f);
            card.setPivotX(0f); card.setPivotY(0f);
            card.setTranslationX(mix(x + px * (1f - sx), targetX - card.getLeft(), p));
            card.setTranslationY(mix(y + py * (1f - sy), targetY - card.getTop(), p));
            card.setScaleX(mix(sx, endScale, p)); card.setScaleY(mix(sy, endScale, p));
        }

        void restore() {
            card.setTranslationX(x); card.setTranslationY(y);
            card.setScaleX(sx); card.setScaleY(sy);
            if (pivotSet) { card.setPivotX(px); card.setPivotY(py); }
            else card.resetPivot();
        }
    }

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    private final class Chrome extends ViewGroup implements ViewTreeObserver.OnPreDrawListener {
        final ControlButton add, power;
        final Rail rail;
        final int slop, actionSize, railSize, railStep;

        Chrome(Context context) {
            super(context);
            slop = ViewConfiguration.get(context).getScaledTouchSlop();
            actionSize = dp(38); railSize = dp(34); railStep = dp(48);
            add = button(ControlSymbol.ADD, "编辑控制中心");
            power = button(ControlSymbol.POWER, "长按打开系统电源菜单");
            add.setOnClickListener(v -> openEditor());
            power.setOnLongClickListener(v -> { powerMenu(); return true; });
            rail = new Rail(context);
            addView(add); addView(power); addView(rail);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnPreDrawListener(this);
        }

        @Override protected void onDetachedFromWindow() {
            ViewTreeObserver observer = getViewTreeObserver();
            if (observer.isAlive()) observer.removeOnPreDrawListener(this);
            super.onDetachedFromWindow();
        }

        @Override public boolean onPreDraw() {
            if (showing && panel.isShown()) followPanel();
            return true;
        }

        // The five controls do not overlap. Avoid a full-screen layer on each fade frame.
        @Override public boolean hasOverlappingRendering() { return false; }

        void followPanel() {
            // The plugin fades individual items before the panel spring settles. Read the
            // animated item, not the panel's alpha (already inherited by all five buttons).
            View source = page == CONNECTIONS && !exiting ? nativeEdit : mediaContent;
            if (!fadeSource(source)) source = source == nativeEdit ? mediaContent : nativeEdit;
            float alpha = 1f;
            if (fadeSource(source)) {
                for (View v = source; v != null && v != panel;
                     v = v.getParent() instanceof View parent ? parent : null) {
                    alpha *= v.getAlpha();
                    if (v == footer) break;
                }
            }
            if (exiting && fadeSource(nativeEdit))
                alpha = Math.min(alpha, nativeEdit.getAlpha());
            alpha = Math.max(0f, Math.min(1f, alpha));
            if (getAlpha() != alpha) setAlpha(alpha);
        }

        private boolean fadeSource(View view) {
            // Page navigation uses INVISIBLE without removing the native animation item.
            return view != null && view.isAttachedToWindow() && view.getVisibility() != GONE;
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && (exiting || getAlpha() <= .01f)) return false;
            return super.dispatchTouchEvent(event);
        }

        void sync() {
            for (int i = 0; i < rail.buttons.length; i++) {
                rail.buttons[i].setDimmed(page != i);
                rail.buttons[i].setSelected(page == i);
                rail.buttons[i].setEnabled(available(i));
            }
        }

        boolean hits(float x, float y) { return hit(add, x, y, false) || hit(power, x, y, false) || hit(rail, x, y, false); }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
            measureExact(add, actionSize, actionSize); measureExact(power, actionSize, actionSize);
            measureExact(rail, railSize, railSize + railStep * 2);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int margin = grid == null || grid.getWidth() <= 0 ? dp(28) : (getWidth() - grid.getWidth()) / 2;
            int top = Math.max(0, Math.round(cardTop() * .26f) - actionSize / 2);
            int inset = Math.max(0, margin + dp(6) - actionSize / 2);
            position(add, inset, top, actionSize, actionSize);
            position(power, getWidth() - inset - actionSize, top, actionSize, actionSize);
            int start = Math.max(dp(112), Math.round(getHeight() * .48f) - rail.getMeasuredHeight() / 2);
            position(rail, getWidth() - railSize, start, railSize, rail.getMeasuredHeight());
            alignHeader();
        }

        int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

        private final class Rail extends ViewGroup {
            final ControlButton[] buttons;
            float y, x;
            boolean swiping, valid;

            Rail(Context context) {
                super(context);
                buttons = new ControlButton[]{button(ControlSymbol.HEART, "常用"), button(ControlSymbol.MUSIC, "音乐"),
                        button(ControlSymbol.ANTENNA, "连接")};
                for (int i = 0; i < buttons.length; i++) {
                    final int target = i;
                    buttons[i].setOnClickListener(v -> select(target, true));
                    addView(buttons[i]);
                }
            }

            @Override protected void onMeasure(int width, int height) {
                setMeasuredDimension(MeasureSpec.getSize(width), MeasureSpec.getSize(height));
                for (ControlButton b : buttons) measureExact(b, railSize, railSize);
            }

            @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
                for (int i = 0; i < buttons.length; i++) position(buttons[i], 0, i * railStep, railSize, railSize);
            }

            @Override public boolean onInterceptTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    x = event.getX(); y = event.getY(); swiping = false; valid = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                } else if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) valid = false;
                else if (event.getActionMasked() == MotionEvent.ACTION_MOVE && valid && vertical(event, slop)) {
                    swiping = true;
                    return true;
                }
                return false;
            }

            @Override public boolean onTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) valid = false;
                if (event.getActionMasked() == MotionEvent.ACTION_MOVE && vertical(event, slop)) swiping = true;
                if (event.getActionMasked() == MotionEvent.ACTION_UP && valid && swiping && vertical(event, dp(22))) {
                    int delta = event.getY() < y ? 1 : -1;
                    for (int target = page + delta; target >= FAVORITES && target <= CONNECTIONS; target += delta) {
                        if (available(target)) { select(target, true); break; }
                    }
                }
                return true;
            }

            private boolean vertical(MotionEvent event, int threshold) {
                return Math.abs(event.getY() - y) >= threshold && Math.abs(event.getY() - y) > Math.abs(event.getX() - x);
            }
        }
    }

    private ControlButton button(ControlSymbol symbol, String label) {
        ControlButton b = new ControlButton(panel.getContext(), symbol);
        b.setContentDescription(label);
        b.setFocusable(true);
        b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        return b;
    }

    private static void measureExact(View v, int width, int height) {
        v.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
    }

    private static void position(View v, int x, int y, int width, int height) { v.layout(x, y, x + width, y + height); }
}
