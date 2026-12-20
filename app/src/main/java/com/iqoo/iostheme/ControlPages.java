package com.iqoo.iostheme;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Matrix;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.IdentityHashMap;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Local navigation for the portrait panel. Reuses the actual cards in their original parents. */
final class ControlPages {
    static final int FAVORITES = 0, MUSIC = 1, CONNECTIONS = 2;
    static final String WINDOW = "com.vivo.systemuiplugin.systemui.vivoqscenter.QSCenterWindowView";
    static final String SCROLLER = "com.vivo.systemuiplugin.systemui.vivoqscenter.view.VivoPanelTileLayoutScrollerView";
    private static final int BOUND = 0x1f00a016;
    private final FrameLayout panel;
    private final Chrome chrome;
    private final IdentityHashMap<View, Integer> hidden = new IdentityHashMap<>();
    private ViewGroup grid;
    private View scroller, media, mediaContent, footer, nativeEdit;
    private ControlCenter.ConnectionCard connection;
    private MusicCard musicCard;
    private CustomControls connectionPage;
    private boolean connectionHeld;
    private final Runnable openConnection = () -> {
        if (this.showing && !this.exiting && this.page == FAVORITES) {
            cancelConnectionTouch();
            connectionHeld = true; select(CONNECTIONS, true);
        }
    };
    private CustomControls custom;
    private View hiddenScroller;
    private boolean customChecked;
    private ControlLayout savedLayout;
    private boolean retriedCustom;
    private boolean connectionReady;
    private ValueAnimator animation;
    private float pull, preview, scale = 1f, opacity = 1f;
    private View status, contentTarget;
    private ControlHeader header;
    private float initialX, initialY, initialAlpha;
    private int pending = -1;
    private int page, savedY;
    private boolean eligible, closing = true, outside, outsideTap, showing, opening;
    private boolean exiting;
    private final PanelEdit edit = new PanelEdit();
    private final PageMotion.HeaderTrack entrance = new PageMotion.HeaderTrack();
    private boolean detailSuspended, secondary;
    private View shadeWindow;
    private ControlHeader closingHeader;
    private float downX, downY;
    private float dragX, dragY, stretch, dragBase, entryScale = 1f;
    private boolean stretchCandidate, cancellingStretch;
    private final PageMotion.PullGesture pullGesture = new PageMotion.PullGesture();
    private ValueAnimator stretchReturn, entryPop;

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

    static void pulled(Object window, float height) {
        Object owner = XposedHelpers.getObjectField(window, "mVivoQSPanel");
        if (!(owner instanceof View view) || !(view.getTag(BOUND) instanceof ControlPages p) || !p.eligible) return;
        if (window instanceof View w) p.shadeWindow = w;
        float threshold = XposedHelpers.getFloatField(window, "mMaxDragDistance");
        if (!(threshold > 0) || !Float.isFinite(height)) return;
        float previous = p.pull;
        p.pull = PageMotion.clamp(height / threshold);
        if (p.pull == 0f) {
            if (previous > 0 || p.showing || p.detailSuspended) visible(view, false);
        } else if ((p.pull > previous || p.pull == 1f && p.closing)
                && (p.closing || p.exiting || !p.showing)) {
            visible(view, true);
        }
        p.finishHeaderHandoff();
        if (p.showing) p.chrome.followPanel();
    }

    // OriginOS also hides the grid for its secondary UI. Only a zero pull or
    // a hidden window may relinquish the whole shade and its entrance track.
    static void secondary(View view, boolean active) {
        ControlPages p = of(view);
        if (p == null) return;
        if (!active && p.shadeWindow != null && p.shadeWindow.isShown() && p.panel.isAttachedToWindow()) {
            float height = XposedHelpers.getFloatField(p.shadeWindow, "mExpandedHeight");
            float max = XposedHelpers.getFloatField(p.shadeWindow, "mMaxDragDistance");
            if (max > 0 && height >= max * .99f) {
                p.pull = 1f;
                p.entrance.frame(android.view.animation.AnimationUtils.currentAnimationTimeMillis(),1f,false,false);
                if (p.closing) visible(view,true);
            }
        }
        if (p.closing) return;
        p.secondary = active;
        if (!active) {
            p.exiting = false;
            p.alignHeader();
        }
        p.refreshChrome();
        p.chrome.postInvalidateOnAnimation();
    }

    static void visible(View view, boolean open) {
        ControlPages p = of(view);
        if (p == null) return;
        if (!open && (p.showing || p.exiting) && p.header != null
                && p.shadeWindow != null && p.shadeWindow.isShown()) {
            p.closingHeader = p.header;
            p.closingHeader.suppressClosingFrame();
        }
        if (open && p.closing && p.connection != null) p.connection.refreshFaces();
        p.closing = !open;
        if (!open) {
            p.secondary = false;
            p.pull = 0f;
            p.entrance.reset();
            p.clearPage(false);
        }
        else {
            p.exiting = false;
            p.alignHeader();
            if (p.header != null) p.header.refreshLabels();
            p.restoreOutgoingPage();
        }
        p.refreshChrome();
        if (open && p.closingHeader != null) {
            if (p.closingHeader != p.header || !p.showing) p.closingHeader.restore();
            p.closingHeader = null;
        }
    }

    private void finishHeaderHandoff() {
        if (closingHeader == null) return;
        if (shadeWindow != null && shadeWindow.isAttachedToWindow() && shadeWindow.isShown()) {
            closingHeader.suppressClosingFrame();
        } else {
            closingHeader.restore();
            closingHeader = null;
        }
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
            p.resetMotion();
            p.chrome.followPanel();
        }
    }

    static void editing(View panel, boolean editing) {
        ControlPages p = of(panel);
        if (p == null) return;
        p.edit.changed(editing);
        if (editing) {
            p.clearPage(true);
            p.refreshChrome();
            p.chrome.discardCustom();
        } else {
            panel.postInvalidateOnAnimation();
        }
    }

    static boolean liveGrid(View grid, boolean gridEditing) {
        ControlPages p = of(grid);
        return p == null ? !gridEditing : p.edit.live(gridEditing, p.shownEditor());
    }

    private void finishEdit() {
        if (!edit.pending()) return;
        try {
            if (!edit.ready(panel.isShown(), shownEditor())) return;
            if (!ControlCenter.refreshAfterEdit(panel)) return;
            edit.restored();
            if (!exiting && pull > 0f) closing = false;
            refreshChrome();
            alignHeader();
        } catch (Throwable t) {
            edit.restored();
            XposedBridge.log("iQOO: refresh after edit failed: " + t.getClass().getSimpleName());
        }
    }

    static boolean keepNativeCardTouch(View scroller) {
        ControlPages p = of(scroller);
        return p != null && p.showing && p.page != FAVORITES;
    }

    static boolean handleTouch(View panel, MotionEvent event) {
        return panel.getTag(BOUND) instanceof ControlPages p && p.filterTouch(event);
    }

    private void cancelConnectionTouch() {
        long now = android.os.SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
        try { panel.dispatchTouchEvent(cancel); } finally { cancel.recycle(); }
    }

    // Observe MOVE before the window can intercept it and cancel the panel.
    // Only a DOWN delivered to the open page can arm a pull.
    static boolean windowTouch(View window, MotionEvent event) {
        Object panel = XposedHelpers.getObjectField(window, "mVivoQSPanel");
        if (!(panel instanceof View view) || !(view.getTag(BOUND) instanceof ControlPages p)) return false;
        return p.handlePull(window, event);
    }

    private boolean handlePull(View window, MotionEvent event) {
        if (cancellingStretch) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            stretchCandidate = false;
            if (pullGesture.finish()) returnStretch();
            return false;
        }
        boolean terminal = action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP;
        if (pullGesture.drain(terminal)) return true;
        if (stretchCandidate || pullGesture.active()) {
            float dx = event.getRawX() - dragX, dy = event.getRawY() - dragY;
            if (action == MotionEvent.ACTION_MOVE) {
                if (!pullGesture.active() && dy > chrome.slop && dy > Math.abs(dx) * 1.25f) {
                    pullGesture.takeOver();
                    outside = outsideTap = false;
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    cancellingStretch = true;
                    try { window.dispatchTouchEvent(cancel); }
                    finally { cancellingStretch = false; cancel.recycle(); }
                    // The native cancel may synchronously reset the visual pull.
                    if (!pullGesture.active()) return true;
                    if (stretchReturn != null) stretchReturn.cancel();
                    dragBase = stretch;
                } else if (!pullGesture.active() && (Math.abs(dx) > chrome.slop || dy < -chrome.slop)) {
                    stretchCandidate = false;
                }
                if (pullGesture.active()) {
                    setStretch(PageMotion.stretch(dy - chrome.slop, dragBase, chrome.pullLimit()));
                    return true;
                }
            } else if (terminal || action == MotionEvent.ACTION_POINTER_DOWN) {
                stretchCandidate = false;
                if (pullGesture.active()) {
                    if (terminal) pullGesture.finish();
                    else pullGesture.interrupt();
                    returnStretch();
                    return true;
                }
            }
        }
        return false;
    }

    private boolean filterTouch(MotionEvent event) {
        if (cancellingStretch) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            dragX = event.getRawX(); dragY = event.getRawY();
            stretchCandidate = page != FAVORITES && showing && !exiting && pull >= .99f
                    && pending < 0
                    && !chrome.hits(dragX, dragY);
            panel.removeCallbacks(openConnection);
            connectionHeld = false;
            outside = false;
            if (!showing || exiting || pull < .99f) return false;
            float x = event.getRawX(), y = event.getRawY();
            // Treat the whole mini grid as one entry even during the first layout
            // or if a tile's press animation temporarily raises its drawing order.
            opening = page == FAVORITES && connection != null && connection.ready()
                    && hit(connection.smallEntry, x, y, false);
            if (page == FAVORITES && connection != null && connection.ready()
                    && hit(connection.card, x, y, false)) {
                downX=x; downY=y;
                panel.postDelayed(openConnection, ViewConfiguration.getLongPressTimeout());
            }
            boolean pageReady = pending < 0 && opacity > .95f
                    && !chrome.rail.scrubbing;
            if (page == FAVORITES && !opening) return false;
            if (chrome.hits(x, y) || (pageReady && page == MUSIC && hit(musicCard,x,y,false)) || (pageReady && page == CONNECTIONS
                    && connectionPage != null && connectionPage.hitsTile(x,y))) return false;
            outside = true;
            outsideTap = pageReady;
            downX = x; downY = y;
            return true;
        }
        if (action != MotionEvent.ACTION_MOVE || Math.hypot(event.getRawX()-downX,event.getRawY()-downY)>chrome.slop)
            panel.removeCallbacks(openConnection);
        if (connectionHeld) { if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) { connectionHeld=false; outside=false; } return true; }
        if (!outside) return false;
        if (action == MotionEvent.ACTION_POINTER_DOWN || (action == MotionEvent.ACTION_MOVE
                && Math.hypot(event.getRawX() - downX, event.getRawY() - downY) > chrome.slop)) outsideTap = false;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            outside = false;
            if (action == MotionEvent.ACTION_UP && outsideTap && showing) {
                if (page == MUSIC || page == CONNECTIONS) closeShade();
                else if (opening && page == FAVORITES && connection != null && connection.ready())
                    connection.smallEntry.performClick();
            }
        }
        return true;
    }

    private void update(ViewGroup next, boolean live, ControlCenter.ConnectionCard card, View media) {
        View nextMedia = directChildOf(next, media);
        View nextScroller = next.getParent() instanceof View scroll && scroll.getParent() instanceof View v
                && SCROLLER.equals(v.getClass().getName()) ? v : null;
        boolean replaced = grid != next || connection != card || this.media != nextMedia
                || mediaContent != media || scroller != nextScroller;
        if (page != FAVORITES && (replaced || !live)) clearPage(true);
        // The plugin can rebuild the native children without replacing the panel.
        boolean ready = card != null && card.ready();
        if (replaced || !live || (savedLayout != null && (connectionReady != ready
                || custom != null && custom.lostSource()))) chrome.discardCustom();
        connectionReady = ready;
        if (connection != card) {
            if (connection != null) connection.pages = null;
            chrome.add.bindSurface(card);
            chrome.power.bindSurface(card);
        }
        grid = next;
        connection = card;
        if (card != null) card.pages = this;
        this.media = nextMedia;
        this.mediaContent = media;
        eligible = live;
        scroller = nextScroller;
        if (page == CONNECTIONS && (connection == null || !connection.ready())) clearPage(true);
        if (shownDetail() && page == CONNECTIONS) clearPage(true);
        refreshChrome();
    }

    private boolean shownDetail() {
        if (!(panel.getParent() instanceof View host)) return false;
        View detail = ControlCenter.child(host, "vivo_qs_detail_container");
        return secondary || detail != null && detail.isShown();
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
        if (eligible && panel.isAttachedToWindow() && ControlCenter.portrait(panel)) {
            if (status == null || !status.isAttachedToWindow()) {
                chrome.restoreHeader();
                status = MainHook.find(panel.getRootView(), "vivo_split_qs_status_icons_container");
            }
            header = ControlHeader.of(status);
            if (header != null) header.position(cardTop());
            chrome.bindService(status);
        }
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
                @Override public void onViewDetachedFromWindow(View v) {
                    if (closingHeader != null) { closingHeader.restore(); closingHeader = null; }
                    clearPage(false); chrome.restoreHeader(); status = null; header = null; restoreFooter();
                }
            });
            for (View v = panel; v != null; v = v.getParent() instanceof View parent ? parent : null) {
                if (!WINDOW.equals(v.getClass().getName())) continue;
                pulled(v, XposedHelpers.getFloatField(v, "mExpandedHeight"));
                break;
            }
            refreshChrome();
        } catch (RuntimeException | LinkageError e) {
            restoreFooter();
            XposedBridge.log("iQOO control pages did not attach: " + e.getClass().getSimpleName());
        }
    }

    private int footerVisibility = -1;

    private void refreshChrome() {
        boolean active = chrome.getParent() == panel && eligible && !closing && !edit.editing() && !shownEditor()
                && panel.isAttachedToWindow() && scroller != null && ControlCenter.portrait(panel);
        detailSuspended = active && shownDetail();
        boolean enable = active && !detailSuspended;
        showing = enable;
        if (chrome.getVisibility() != (enable ? View.VISIBLE : View.GONE))
            chrome.setVisibility(enable ? View.VISIBLE : View.GONE);
        if (!enable) {
            resetMotion();
            // Leave the source tile in place while its native detail view is open.
            if (active) chrome.holdDetail();
            else chrome.restoreHeader();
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

    void select(int next, boolean animate) {
        if (!showing || exiting || shownDetail() || !available(next)) return;
        if (next == page && pending < 0) return;
        stopAnimation();
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            changePage(next);
            setFrame(1, 1, 0);
            return;
        }
        if (next == page) { chrome.sync(); rebound(); return; }
        pending = next;
        chrome.sync();
        animateTo(.9f, .30f, 0f, 112, () -> {
            pending = -1;
            if (available(next)) changePage(next);
            setFrame(.87f, .30f, 0f);
            rebound();
        });
    }

    private void changePage(int next) {
        if (page == next) return;
        resetEntryPop();
        resetStretch();
        restoreContent();
        if (page != FAVORITES) releasePage(true);
        if (next == FAVORITES) { chrome.followPanel(); applyContentFrame(); return; }
        try {
            savedY = scroller.getScrollY();
            XposedHelpers.callMethod(scroller, "stopScrollAndFling");
            scroller.scrollTo(0, 0);
            page = next;
            if (page == MUSIC) {
                musicCard = new MusicCard(mediaContent,connection);
                chrome.addView(musicCard,0);
                chrome.placeMusic();
            } else {
                connectionPage = new CustomControls(panel.getContext(), ControlLayout.connections());
                connectionPage.styleConnections();
                if (!connectionPage.populate(grid, connection, null, grid.getWidth(),
                        chrome.getHeight()-cardTop()-chrome.dp(45))) { clearPage(true); return; }
                chrome.addView(connectionPage,0);
                chrome.placeConnections();
            }
            for (int i = 0; i < grid.getChildCount(); i++) {
                View child = grid.getChildAt(i);
                hide(child);
            }
            if (grid.getParent() instanceof ViewGroup siblings) {
                for (int i = 0; i < siblings.getChildCount(); i++) {
                    View child = siblings.getChildAt(i);
                    if (child != grid) hide(child);
                }
            }
            chrome.sync();
            applyContentFrame();
            chrome.followPanel();
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError e) {
            clearPage(true);
            XposedBridge.log("iQOO control page fell back to favorites: " + e.getClass().getSimpleName());
        }
    }

    private boolean available(int next) {
        return next == FAVORITES || next == MUSIC && media != null
                && (page != FAVORITES || media.getVisibility() == View.VISIBLE)
                || next == CONNECTIONS && connection != null && connection.ready();
    }

    private void setFrame(float newScale, float alpha, float held) {
        scale = newScale;
        opacity = PageMotion.clamp(alpha);
        preview = PageMotion.clamp(held);
        applyContentFrame();
        chrome.followPanel();
    }

    private void applyContentFrame() {
        float contentAlpha = opacity;
        View target = page == MUSIC ? musicCard : page == CONNECTIONS ? connectionPage : custom != null && custom.isShown() ? custom : scroller;
        if (contentTarget != target) restoreContent();
        float renderedScale = scale * entryScale;
        if (renderedScale == 1f && contentAlpha == 1f) restoreContent();
        else if (target != null) {
            if (contentTarget == null) {
                contentTarget = target;
                initialX = target.getScaleX(); initialY = target.getScaleY();
                initialAlpha = target.getTransitionAlpha();
            }
            float sx = initialX * renderedScale, sy = initialY * renderedScale, alpha = initialAlpha * contentAlpha;
            if (target.getScaleX() != sx) target.setScaleX(sx);
            if (target.getScaleY() != sy) target.setScaleY(sy);
            if (target.getTransitionAlpha() != alpha) target.setTransitionAlpha(alpha);
        }

    }

    private void restoreOutgoingPage() {
        View outgoing = page == MUSIC ? musicCard : page == CONNECTIONS ? connectionPage
                : custom != null && custom.isShown() ? custom : scroller;
        if (outgoing != null) outgoing.setTransitionAlpha(1f);
    }

    private void popIncomingPage() {
        if (entryPop != null) entryPop.cancel();
        entryScale = .88f;
        applyContentFrame();
        entryPop = ValueAnimator.ofFloat(0f, 1f);
        entryPop.setInterpolator(new LinearInterpolator());
        entryPop.setDuration(340);
        entryPop.addUpdateListener(a -> {
            entryScale = mix(.88f, 1f, PageMotion.spring(a.getAnimatedFraction()));
            applyContentFrame();
        });
        entryPop.start();
    }

    private void setStretch(float value) {
        stretch = value;
        if (showing) chrome.followPanel();
    }

    private void returnStretch() {
        if (stretchReturn != null) stretchReturn.cancel();
        if (stretch == 0f || !ValueAnimator.areAnimatorsEnabled()) { setStretch(0f); return; }
        float start = stretch;
        stretchReturn = ValueAnimator.ofFloat(0f, 1f);
        stretchReturn.setInterpolator(new LinearInterpolator());
        stretchReturn.setDuration(390);
        stretchReturn.addUpdateListener(a -> setStretch(start * (1f - PageMotion.spring(a.getAnimatedFraction()))));
        stretchReturn.start();
    }

    private void resetStretch() {
        stretchCandidate = false;
        pullGesture.interrupt();
        if (stretchReturn != null) { stretchReturn.cancel(); stretchReturn = null; }
        if (stretch != 0f) setStretch(0f);
    }

    private void restoreContent() {
        if (contentTarget == null) return;
        contentTarget.setScaleX(initialX); contentTarget.setScaleY(initialY);
        contentTarget.setTransitionAlpha(initialAlpha);
        contentTarget = null;
    }

    private void rebound() {
        if (ValueAnimator.areAnimatorsEnabled()) animateTo(1f, 1f, 0f, 440, null);
        else setFrame(1f, 1f, 0f);
    }

    private void animateTo(float endScale, float endAlpha, float endPreview, long duration, Runnable then) {
        float startScale = scale, startAlpha = opacity, startPreview = preview;
        ValueAnimator next = ValueAnimator.ofFloat(0f, 1f);
        next.setDuration(duration);
        next.setInterpolator(new LinearInterpolator());
        animation = next;
        next.addUpdateListener(value -> {
            if (animation != next) return;
            float t = value.getAnimatedFraction();
            float size = endPreview == 1f ? t : endScale == 1f ? PageMotion.spring(t) : PageMotion.ease(t);
            float fade = endPreview == 1f ? t : PageMotion.ease(t * (endScale == 1f ? 3.2f : 1f));
            setFrame(mix(startScale, endScale, size), mix(startAlpha, endAlpha, fade),
                    mix(startPreview, endPreview, fade));
        });
        next.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animator) {
                if (animation != next) return;
                animation = null;
                setFrame(endScale, endAlpha, endPreview);
                if (then != null) then.run();
            }
        });
        next.start();
    }

    private void stopAnimation() {
        ValueAnimator current = animation;
        animation = null;
        pending = -1;
        if (current != null) current.cancel();
    }

    private void resetEntryPop() {
        if (entryPop != null) { entryPop.cancel(); entryPop = null; }
        entryScale = 1f;
    }

    private void resetMotion() {
        resetStretch();
        resetEntryPop();
        chrome.rail.abort();
        stopAnimation();
        restoreContent();
        scale = opacity = 1f; preview = 0f;
        chrome.sync();
    }

    private void hide(View view) {
        if (view.getVisibility() != View.VISIBLE) return;
        hidden.putIfAbsent(view, view.getVisibility());
        view.setVisibility(View.INVISIBLE);
    }

    private void clearPage(boolean restoreScroll) {
        panel.removeCallbacks(openConnection);
        resetMotion();
        releasePage(restoreScroll);
    }

    private void releasePage(boolean restoreScroll) {
        if(connectionPage!=null){chrome.removeView(connectionPage);connectionPage=null;}
        if (musicCard != null) { chrome.removeView(musicCard); musicCard = null; }
        if (connection != null) connection.expand(false);
        hidden.forEach((v, visibility) -> {
            if (v.getVisibility() == View.INVISIBLE) v.setVisibility(visibility);
        });
        hidden.clear();
        if (page != FAVORITES && restoreScroll && scroller != null) scroller.scrollTo(0, savedY);
        page = FAVORITES;
        chrome.sync();
    }

    private void closeShade() {
        for (View v = panel; v != null; v = v.getParent() instanceof View p ? p : null) {
            if (!WINDOW.equals(v.getClass().getName())) continue;
            try { XposedHelpers.callMethod(v, "collapseVivoQSCenterView", true); }
            catch (Throwable t) { unavailable("暂时无法收起控制中心"); }
            return;
        }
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

    static boolean hit(View view, float x, float y, boolean circle) {
        if (view == null || !view.isShown() || view.getWidth() <= 0 || view.getHeight() <= 0) return false;
        return insideBounds(view,x,y,circle);
    }

    private static boolean insideBounds(View view, float x, float y, boolean circle) {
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

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    private final class Chrome extends ViewGroup implements ViewTreeObserver.OnPreDrawListener {
        final ControlButton add, power;
        private View nativeContent;
        final TextView serviceLabel;
        RunningService service;
        final NativeValue pageY = new NativeValue();
        float serviceGap;
        View shiftedPage;
        float presence;
        boolean serviceWanted;
        ValueAnimator serviceAnimation;
        final Rail rail;
        final int slop, actionSize, railSize, railStep;
        private final Runnable refreshTheme = this::refreshTiles;

        private void refreshTiles() {
            if (!isAttachedToWindow() || edit.editing() || shownEditor()) return;
            try {
                ControlCenter.refreshAfterEdit(panel);
                if (connection != null) { connection.refreshFaces(); connection.root.requestLayout(); }
                if (connectionPage != null) connectionPage.refreshFaces();
                if (custom != null) custom.refreshFaces();
            } catch (RuntimeException | LinkageError ignored) { }
        }

        @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
            super.onConfigurationChanged(config);
            removeCallbacks(refreshTheme);
            postOnAnimation(refreshTheme);
        }

        Chrome(Context context) {
            super(context);
            slop = ViewConfiguration.get(context).getScaledTouchSlop();
            actionSize = dp(38); railSize = dp(34); railStep = dp(48);
            add = button(ControlSymbol.ADD, "编辑控制中心");
            power = button(ControlSymbol.POWER, "长按打开系统电源菜单");
            add.bindSurface(null);
            power.bindSurface(null);
            add.setOnClickListener(v -> openEditor());
            power.setOnLongClickListener(v -> { powerMenu(); return true; });
            serviceLabel = new TextView(context);
            serviceLabel.setText(RunningService.LABEL + "\u2009\u203a");
            serviceLabel.setContentDescription(RunningService.LABEL);
            serviceLabel.setTextColor(0xffffffff);
            serviceLabel.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
            serviceLabel.setGravity(android.view.Gravity.CENTER);
            serviceLabel.setSingleLine(true);
            serviceLabel.setIncludeFontPadding(false);
            serviceLabel.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            serviceLabel.setVisibility(INVISIBLE);
            serviceLabel.setOnClickListener(v -> {
                if (service != null && !service.open()) unavailable("暂时无法打开正在运行的服务");
            });
            rail = new Rail(context);
            addView(add); addView(power); addView(serviceLabel); addView(rail);
        }

        void bindService(View root) {
            RunningService next = RunningService.bind(root);
            if (next == service) return;
            if (service != null) service.restore();
            service = next;
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            try {
                if (XposedHelpers.callMethod(panel, "getPanelCContainer") instanceof View content
                        && content != panel && content != this) nativeContent = content;
            } catch (RuntimeException | LinkageError ignored) { /* Keep vertical motion on other builds. */ }
            getViewTreeObserver().addOnPreDrawListener(this);
        }

        @Override protected void onDetachedFromWindow() {
            removeCallbacks(refreshTheme);
            ViewTreeObserver observer = getViewTreeObserver();
            if (observer.isAlive()) observer.removeOnPreDrawListener(this);
            entrance.reset();
            restoreHeader();
            nativeContent = null;
            super.onDetachedFromWindow();
        }

        @Override public boolean onPreDraw() {
            finishEdit();
            finishHeaderHandoff();
            if (secondary && panel.isShown() && !exiting && pull > 0f) {
                // The card may still be opaque on the first frames of an outgoing
                // animation. Only the native panel knows when it has actually returned.
                try {
                    if (Boolean.FALSE.equals(XposedHelpers.callMethod(panel,"isShowOtherSecondary")))
                        secondary(panel, false);
                } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError ignored) { }
            }
            // Native detail dismissal may only change visibility, without laying out the grid.
            if ((showing || detailSuspended) && detailSuspended != shownDetail()) {
                refreshChrome();
            } else if (showing && panel.isShown() && ControlCenter.portrait(panel) && !edit.editing()) {
                if (getWidth() > 0 && getHeight() > 0 && getWindowVisibility() == VISIBLE
                        && entrance.frame(android.view.animation.AnimationUtils.currentAnimationTimeMillis(),
                                pull, ValueAnimator.areAnimatorsEnabled(), exiting)) {
                    postInvalidateOnAnimation();
                }
                followPanel();
            }
            else if (showing && !secondary && (closing || pull <= 0f)) restoreHeader();
            return true;
        }

        // The five controls do not overlap. Avoid a full-screen layer on each fade frame.
        @Override public boolean hasOverlappingRendering() { return false; }

        void followPanel() {
            if (!showing) return;
            updateCustom();
            // OriginOS fades this native container during horizontal switching.
            // Chrome is its sibling and does not otherwise inherit that fade.
            setOpacity(this, nativeContent == null ? 1f : nativeContent.getAlpha());
            // The plugin fades individual items before the panel spring settles. Read the
            // animated item, not the panel's alpha (already inherited by all five buttons).
            View source = page != FAVORITES && !exiting ? nativeEdit : mediaContent;
            if (!fadeSource(source)) source = source == nativeEdit ? mediaContent : nativeEdit;
            float alpha = 1f;
            if (fadeSource(source)) {
                for (View v = source; v != null && v != panel;
                     v = v.getParent() instanceof View parent ? parent : null) {
                    alpha *= v.getAlpha();
                }
            }
            if (exiting && fadeSource(nativeEdit))
                alpha = Math.min(alpha, nativeEdit.getAlpha());
            alpha = PageMotion.clamp(alpha);
            // Navigation is not part of the outgoing page. Once open, its alpha
            // does not depend on any of the cards touched by the current page change.
            float railAlpha = PageMotion.railAlpha(pull, exiting, alpha);
            if (exiting) {
                View outgoing = page == MUSIC ? musicCard : page == CONNECTIONS ? connectionPage
                        : custom != null && custom.isShown() ? custom : scroller;
                if (outgoing != null) outgoing.setTransitionAlpha(railAlpha);
            }
            // Fade the outer controls with the native cards during a shade fling.
            float cardAlpha = page == FAVORITES && !detailSuspended && (exiting || pull < .99f)
                    && fadeSource(mediaContent) && mediaContent.isShown() ? PageMotion.clamp(mediaContent.getAlpha()) : 1f;
            setOpacity(rail, Math.min(railAlpha, cardAlpha));

            // The button views live in the moving panel, while the status row is hosted by
            // its sibling. Drive both in window space from the same native pull height.
            float progress = entrance.position();
            float topAlpha = PageMotion.shadeHeaderAlpha(progress, preview);
            topAlpha *= exiting ? Math.min(alpha, cardAlpha) : cardAlpha;
            shiftPage(dp(24) * PageMotion.serviceSpace(pull, presence));
            float bounce = PageMotion.headerPull(page == CONNECTIONS ? Math.min(stretch, pullLimit())
                    : page == MUSIC ? stretch : 0f);
            float buttonShift = -panel.getTranslationY() + bounce * .45f;
            float actionScale = PageMotion.actionScale(progress);
            add.setScaleX(actionScale); add.setScaleY(actionScale);
            power.setScaleX(actionScale); power.setScaleY(actionScale);
            move(add, buttonShift); move(power, buttonShift);
            float actionAlpha = topAlpha * PageMotion.actionReveal(progress);
            setOpacity(add, actionAlpha); setOpacity(power, actionAlpha);
            setEnabled(add, actionAlpha > .9f && pull >= .99f && !exiting);
            setEnabled(power, add.isEnabled());
            boolean hasService = service != null && serviceLabel.getWidth() > 0 && service.visible();
            if (service != null) service.mirror(hasService);
            if (!exiting) setServiceWanted(hasService);
            float gap = serviceGap;
            if (header != null && status.isAttachedToWindow()) header.follow(progress,
                    gap * PageMotion.ease(progress * 1.65f) + bounce, topAlpha, (1f - PageMotion.clamp(preview)) * getAlpha(),exiting);
            if (custom != null) move(custom, gap);
            move(rail, gap);
            float reveal = PageMotion.serviceReveal(progress, presence);
            float labelAlpha = topAlpha * reveal;
            move(serviceLabel, buttonShift + bounce * .27f - dp(8) * (1f - reveal));
            float size = .95f + .05f * reveal;
            serviceLabel.setScaleX(size);
            serviceLabel.setScaleY(size);
            setOpacity(serviceLabel, labelAlpha);
            setEnabled(serviceLabel, hasService && add.isEnabled() && labelAlpha > .9f);
            int visibility = labelAlpha > .001f ? VISIBLE : INVISIBLE;
            if (serviceLabel.getVisibility() != visibility) serviceLabel.setVisibility(visibility);
        }

        private void setServiceWanted(boolean wanted) {
            if (serviceWanted == wanted) return;
            serviceWanted = wanted;
            if (serviceAnimation != null) serviceAnimation.cancel();
            float from = presence, to = wanted ? 1f : 0f;
            // Early in a pull the finger already controls the entrance. For a
            // change while open, spring from the actual frame, even on reversal.
            if (pull < .06f || !ValueAnimator.areAnimatorsEnabled()) {
                presence = to;
                return;
            }
            ValueAnimator motion = ValueAnimator.ofFloat(0f, 1f);
            serviceAnimation = motion;
            motion.setInterpolator(new LinearInterpolator());
            motion.setDuration(wanted ? 400 : 340);
            motion.addUpdateListener(frame -> {
                presence = mix(from, to, PageMotion.spring(frame.getAnimatedFraction()));
                invalidate();
            });
            motion.start();
        }

        private float pullLimit() {
            int limit = dp(88);
            if (musicCard != null) return PageMotion.pullRoom(getHeight() - musicCard.getTop()
                    - (int)Math.ceil(serviceGap) - dp(8), musicCard.getHeight(), limit);
            if (page != CONNECTIONS || connectionPage == null) return limit;
            int viewport = getHeight() - connectionPage.getTop() - (int)Math.ceil(serviceGap) - dp(8);
            return PageMotion.pullRoom(viewport, connectionPage.contentHeight(), limit);
        }

        private void shiftPage(float gap) {
            serviceGap = gap;
            // Alternate pages belong to Chrome. Only the native scroller has a
            // system translation to preserve. Never feed a drag back as its base.
            View next = page == FAVORITES && gap != 0f ? scroller : null;
            if (shiftedPage != next) {
                if (shiftedPage != null) move(shiftedPage, pageY.release(shiftedPage.getTranslationY()));
                shiftedPage = next;
            }
            if (next != null) next.setTranslationY(pageY.offset(next.getTranslationY(), gap));
            if (musicCard != null) move(musicCard,gap + Math.min(stretch,pullLimit()));
            if (page == CONNECTIONS && connectionPage != null) {
                move(connectionPage, gap);
                connectionPage.pullRows(Math.min(stretch, pullLimit()));
            }
        }

        private void updateCustom() {
            if (page != FAVORITES || scroller == null) { hideCustom(); return; }
            if ((!customChecked || savedLayout != null && !retriedCustom && connection != null
                    && connection.extras[1] != null && (custom == null || custom.hasUnavailable())) && grid != null && grid.getWidth() > 0 && getHeight() > cardTop()) {
                boolean retry = customChecked;
                customChecked = true;
                retriedCustom |= retry;
                try {
                    if (!retry) {
                    var prefs = new de.robv.android.xposed.XSharedPreferences("com.iqoo.iostheme", "control_layout");
                    savedLayout = ControlLayout.parse(prefs.getString("layout", null));
                    }
                    if (savedLayout != null) {
                        CustomControls candidate = new CustomControls(getContext(), savedLayout);
                        candidate.openConnections = () -> select(CONNECTIONS, true);
                        if (candidate.populate(grid, connection, mediaContent, grid.getWidth(), getHeight()-cardTop()-dp(54))) {
                            if (custom != null) removeView(custom);
                            custom = candidate;
                            addView(custom, 0);
                            placeCustom();
                        }
                    }
                } catch (Throwable t) { XposedBridge.log("iQOO: custom layout unavailable: " + t.getClass().getSimpleName()); }
            }
            if (custom == null) return;
            if (custom.getVisibility() != VISIBLE) { custom.setVisibility(VISIBLE); custom.refreshTiles(); }
            if (scroller.getVisibility() == VISIBLE) { hiddenScroller = scroller; scroller.setVisibility(INVISIBLE); }
        }

        private void discardCustom() {
            hideCustom();
            if (custom != null) {
                if (contentTarget == custom) restoreContent();
                removeView(custom);
                custom = null;
            }
            customChecked = retriedCustom = false;
            savedLayout = null;
        }

        private void hideCustom() {
            if (custom != null) custom.setVisibility(GONE);
            if (hiddenScroller != null && hiddenScroller.getVisibility() == INVISIBLE) hiddenScroller.setVisibility(VISIBLE);
            hiddenScroller = null;
        }

        private void placeCustom() {
            if (custom == null || grid == null) return;
            int width = grid.getWidth(), height = Math.max(1,getHeight()-cardTop()-dp(54));
            custom.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST));
            int w=custom.getMeasuredWidth(), h=custom.getMeasuredHeight();
            position(custom,(getWidth()-w)/2,cardTop(),w,h);
        }

        private void holdDetail() {
            hideCustom();
            if (serviceAnimation != null && serviceAnimation.isRunning()) serviceAnimation.end();
            shiftPage(dp(24) * PageMotion.serviceSpace(pull, presence));
            if (header != null) header.restore();
        }

        void restoreHeader() {
            hideCustom();
            if (header != null && header != closingHeader) header.restore();
            if (service != null) service.restore();
            if (serviceAnimation != null) serviceAnimation.cancel();
            serviceAnimation = null;
            presence = 0f;
            serviceWanted = false;
            shiftPage(0f);
            move(rail, 0f);
            serviceLabel.setEnabled(false);
            serviceLabel.setVisibility(INVISIBLE);
        }

        private void setEnabled(View v, boolean value) { if (v.isEnabled() != value) v.setEnabled(value); }
        private void setOpacity(View v, float value) { if (v.getAlpha() != value) v.setAlpha(value); }
        private void move(View v, float y) { if (Math.abs(v.getTranslationY() - y) > .01f) v.setTranslationY(y); }

        private boolean fadeSource(View view) {
            // Page navigation uses INVISIBLE without removing the native animation item.
            return view != null && view.isAttachedToWindow() && view.getVisibility() != GONE;
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && (exiting || pull < .99f || getAlpha() < .9f)) return false;
            return super.dispatchTouchEvent(event);
        }

        void sync() {
            int current = pending >= 0 ? pending : page;
            rail.updateHighlight(current);
            for (int i = 0; i < rail.buttons.length; i++) {
                rail.buttons[i].setSelected(current == i);
                rail.buttons[i].setEnabled(available(i));
            }
        }

        boolean hits(float x, float y) {
            if (getAlpha() < .9f) return false;
            return page == FAVORITES && hit(custom, x, y, false) || add.isEnabled() && hit(add, x, y, false) || power.isEnabled() && hit(power, x, y, false)
                    || serviceLabel.isEnabled() && hit(serviceLabel, x, y, false)
                    || rail.getAlpha() > .01f && hit(rail, x, y, false);
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
            measureExact(add, actionSize, actionSize); measureExact(power, actionSize, actionSize);
            measureExact(serviceLabel, Math.min(dp(104), getMeasuredWidth() / 2), actionSize);
            measureExact(rail, railSize, railSize + railStep * 2);
        }

        void placeMusic() {
            if (musicCard == null || grid == null) return;
            int width = Math.min(grid.getWidth(),getWidth()-2*(railSize+dp(4)));
            int height = Math.min(Math.round(width*1.55f),getHeight()-cardTop()-dp(100));
            if (width <= 0 || height <= 0) return;
            measureExact(musicCard,width,height);
            position(musicCard,(getWidth()-width)/2,cardTop(),width,height);
        }

        void placeConnections() {
            if(connectionPage==null || grid==null)return;
            connectionPage.reservePull(dp(88));
            connectionPage.measure(MeasureSpec.makeMeasureSpec(grid.getWidth(),MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(Math.max(1,getHeight()-cardTop()-dp(45)),MeasureSpec.AT_MOST));
            int w=connectionPage.getMeasuredWidth(),h=connectionPage.getMeasuredHeight();
            position(connectionPage,(getWidth()-w)/2,cardTop(),w,h);
            connectionPage.setPivotX(w * .5f);
            connectionPage.setPivotY(connectionPage.contentHeight() * .5f);
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int margin = grid == null || grid.getWidth() <= 0 ? dp(28) : (getWidth() - grid.getWidth()) / 2;
            int center = Math.round(cardTop() * .26f);
            if (android.os.Build.VERSION.SDK_INT >= 28 && getRootWindowInsets() != null
                    && getRootWindowInsets().getDisplayCutout() != null) {
                int safe = getRootWindowInsets().getDisplayCutout().getSafeInsetTop();
                center = Math.max(center, Math.min(Math.round(cardTop() * .41f), safe + dp(11)));
            }
            int top = Math.max(0, center - actionSize / 2);
            int inset = Math.max(0, margin + dp(6) - actionSize / 2);
            position(add, inset, top, actionSize, actionSize);
            position(power, getWidth() - inset - actionSize, top, actionSize, actionSize);
            int labelWidth = serviceLabel.getMeasuredWidth();
            int serviceCenter = Math.max(center + dp(24), dp(74));
            position(serviceLabel, (getWidth() - labelWidth) / 2, serviceCenter - actionSize / 2, labelWidth, actionSize);
            int start = Math.max(dp(112), Math.round(getHeight() * .48f) - rail.getMeasuredHeight() / 2);
            position(rail, getWidth() - railSize, start, railSize, rail.getMeasuredHeight());
            placeCustom();
            placeMusic();
            placeConnections();
            alignHeader();
            if (showing) followPanel();
        }

        int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

        private final class Rail extends ViewGroup {
            final ControlButton[] buttons;
            final float[] highlight = {1f, 0f, 0f};
            final int lift = dp(6);
            final float[] pop = new float[3], startPop = new float[3];
            final float[] pull = new float[3];
            final Runnable settle = () -> animatePop(-1);
            ValueAnimator popAnimation;
            int raised = -1;
            float lastMotionY;
            float y, x;
            boolean tracking, scrubbing;
            int hovered = -1;
            final Runnable longPress = () -> { if (tracking) scrub(y); };

            Rail(Context context) {
                super(context);
                setClipChildren(false);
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

            // Transform only the glyphs. The gesture bounds and page thresholds stay fixed.
            void renderHighlight() {
                for (int i = 0; i < buttons.length; i++) {
                    ControlButton icon = buttons[i];
                    float amount = pop[i];
                    float size = 1f + .20f * amount;
                    float stretch = Math.abs(pull[i]) * amount;
                    icon.setTranslationX(-lift * amount);
                    icon.setTranslationY(lift * .60f * pull[i] * amount);
                    icon.setScaleX(size - .045f * stretch);
                    icon.setScaleY(size + .09f * stretch);
                    icon.setHighlight(Math.max(highlight[i], amount));
                }
            }

            // The icon can settle while the finger is still holding the scaled page.
            private void animatePop(int target) {
                if (raised == target) return;
                raised = target;
                if (popAnimation != null) popAnimation.cancel();
                System.arraycopy(pop, 0, startPop, 0, pop.length);
                ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
                popAnimation = anim;
                anim.setInterpolator(new LinearInterpolator());
                anim.setDuration(target < 0 ? 270 : 100);
                anim.addUpdateListener(frame -> {
                    float t = frame.getAnimatedFraction();
                    float progress = target < 0 ? PageMotion.spring(t) : PageMotion.ease(t);
                    for (int i = 0; i < pop.length; i++)
                        pop[i] = mix(startPop[i], i == target ? 1f : 0f, progress);
                    renderHighlight();
                });
                anim.start();
            }

            private void trackPop(int target, float position) {
                if (!ValueAnimator.areAnimatorsEnabled()) return;
                boolean changed = target != hovered;
                if (!changed && Math.abs(position - lastMotionY) < dp(3)) return;
                animatePop(available(target) ? target : -1);
                if (raised >= 0) {
                    // Keep the outgoing icon's last bend as it shrinks. A quick
                    // reversal picks up its current shape instead of snapping.
                    float desired = PageMotion.pull(position, railSize, railStep, target);
                    pull[target] = mix(pull[target], desired, 1f - .55f * PageMotion.clamp(pop[target]));
                    renderHighlight();
                }
                lastMotionY = position;
                removeCallbacks(settle);
                if (raised >= 0) postDelayed(settle, 160);
            }

            @Override public boolean dispatchTouchEvent(MotionEvent event) {
                // Leave accessibility activation on the actual focusable buttons.
                if (event.isFromSource(android.view.InputDevice.SOURCE_TOUCHSCREEN)) return onTouchEvent(event);
                return super.dispatchTouchEvent(event);
            }

            @Override public boolean onTouchEvent(MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN -> {
                        if (exiting || !showing || getAlpha() <= .01f) return false;
                        x = event.getX(); y = event.getY();
                        tracking = true; scrubbing = false; hovered = -1;
                        getParent().requestDisallowInterceptTouchEvent(true);
                        postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                    }
                    case MotionEvent.ACTION_MOVE -> {
                        if (tracking && (scrubbing || Math.abs(event.getY() - y) > slop)) scrub(event.getY());
                        else if (tracking && Math.abs(event.getX() - x) > slop) finish(false, y);
                    }
                    case MotionEvent.ACTION_UP -> finish(true, event.getY());
                    case MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> finish(false, y);
                }
                return true;
            }

            private void scrub(float y) {
                if (!showing || exiting) { abort(); return; }
                int target = PageMotion.target(y, railSize, railStep, hovered, dp(3));
                if (!scrubbing) {
                    removeCallbacks(longPress);
                    stopAnimation();
                    chrome.sync(); // A pending tap may have highlighted a different page.
                    scrubbing = true;
                    if (ValueAnimator.areAnimatorsEnabled()) animateTo(PageMotion.HELD, 1, 1, 95, null);
                    else setFrame(PageMotion.HELD, 1, 1);
                }
                trackPop(target, y);
                hovered = target;
                if (available(target) && target != page) {
                    // Switch the content on the same MOVE as the selection. The rail
                    // stays attached and keeps this pointer through all three pages.
                    changePage(target);
                    if (page == target && ValueAnimator.areAnimatorsEnabled()) popIncomingPage();
                }
            }

            void updateHighlight(int target) {
                for (int i = 0; i < buttons.length; i++) {
                    highlight[i] = i == target ? 1f : 0f;
                }
                renderHighlight();
            }

            private void finish(boolean up, float y) {
                if (!tracking) return;
                if (up && scrubbing) scrub(y);
                boolean wasScrubbing = scrubbing;
                stopTracking();
                if (wasScrubbing) {
                    animatePop(-1);
                    stopAnimation();
                    // Hand the currently displayed size to a single release spring.
                    scale *= entryScale;
                    resetEntryPop();
                    rebound();
                } else if (up) {
                    int target = PageMotion.target(y, railSize, railStep, -1, 0);
                    if (available(target)) buttons[target].performClick();
                }
            }

            void abort() {
                stopTracking();
                if (popAnimation != null) popAnimation.cancel();
                popAnimation = null;
                raised = -1;
                java.util.Arrays.fill(pop, 0f);
                java.util.Arrays.fill(pull, 0f);
                renderHighlight();
            }

            private void stopTracking() {
                removeCallbacks(longPress);
                removeCallbacks(settle);
                if (tracking && getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                tracking = scrubbing = false;
                hovered = -1;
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
