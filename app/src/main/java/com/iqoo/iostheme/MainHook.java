package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.HashSet;
import java.lang.ref.WeakReference;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** OriginOS 6 / PD2352M. Theme the native bars in the SystemUI process. */
public final class MainHook implements IXposedHookLoadPackage {
    private static final String SYSTEM = "com.android.systemui";
    private static final String BAR = SYSTEM + ".statusbar.phone.PhoneStatusBarView";
    private static final String LOCK = "com.vivo.systemui.statusbar.phone.VivoKeyguardStatusBarView";
    private static final String PLUGIN = "com.vivo.systemuiplugin";
    private static final String HEADER_CLOCK = PLUGIN + ".android.systemui.statusbar.policy.Clock";
    private static final String HEADER = PLUGIN + ".systemui.statusbar.header.VivoQSHeader";
    private static final String NETWORK = "com.vivo.systemui.statusbar.network.";
    private static final String WIFI_TASK = SYSTEM + ".statusbar.pipeline.wifi.ui.binder.WifiViewBinder$bind$updateTask$1";
    private static final String ACTIVATABLE_NOTIFICATION =
            SYSTEM + ".statusbar.notification.row.ActivatableNotificationView";
    static final String BATTERY = "com.vivo.systemui.battery.VivoHorBatteryIconView";
    private static final int CLOCK = 0x1f00a000;
    static final int SIGNAL = 0x1f00a001, WIFI = 0x1f00a002;
    private static final int HIDDEN_PERCENT = 0x1f00a003;
    private static final int NETWORK_ROW = 0x1f00a004;
    private static final int PLANE = 0x1f00a009;
    private static final int INNER_DRAWN = 0x1f00a00b;
    private static final int WATCH_METER = 0x1f00a00c;
    private static final int CLOCK_TINT_WATCH = 0x1f00a011;
    private volatile WeakReference<TextView> homeClock = new WeakReference<>(null);
    private volatile boolean locating, locationOff;
    private volatile WeakReference<TextView> transitionClock = new WeakReference<>(null);
    private int splitIconsId;
    private ClassLoader panelLoader;
    private final Set<String> logged = new HashSet<>();
    private final ThreadLocal<IosIconDrawer> drawers = ThreadLocal.withInitial(IosIconDrawer::new);
    private int errors;
    private int notificationCardHits;
    private boolean notificationObserverRegistered;

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam pkg) {
        if (!SYSTEM.equals(pkg.packageName) || !SYSTEM.equals(pkg.processName)) return;
        ClassLoader cl = pkg.classLoader;
        Class<?> materialApi = XposedHelpers.findClassIfExists(PanelSurface.DELEGATOR,cl);
        if (materialApi != null) observeMaterial(cl);
        observeNotificationCards(cl);
        hook(cl, BAR, "onFinishInflate", after(p -> {
            View root = (View) p.thisObject;
            View clock = find(root, "clock");
            if (clock instanceof TextView) {
                root.setTag(CLOCK, clock);
                styleClock((TextView) clock, true);
                homeClock = new WeakReference<>((TextView) clock);
                HomeStatus.bind(root, (TextView) clock);
                BatteryFlight.bindHome(root);
                syncStatus();
                once("home clock styled");
            }
        }));
        hook(cl, SYSTEM + ".statusbar.policy.Clock", "onDensityOrFontScaleChanged", after(p -> {
            TextView clock = (TextView) p.thisObject;
            View root = statusBar(clock);
            if (root != null && root.getTag(CLOCK) == clock) styleClock(clock, true);
        }));
        // OriginOS copies the text, typeface, tint and size, but not the text metrics.
        hook(cl, "com.vivo.systemui.animation.header.VivoQsHeaderTransitionAnimationController",
                "setFakeClockStyle", after(p -> {
                    Object host = XposedHelpers.getObjectField(p.thisObject, "mHostClock");
                    Object copy = XposedHelpers.getObjectField(p.thisObject, "mFakeClock");
                    if (!(host instanceof TextView source) || source != homeClock.get()
                            || !(copy instanceof TextView target) || target != find(target, "fake_bar_clock")) return;
                    transitionClock = new WeakReference<>(target);
                    ClockFace.matchTransition(source, target);
                    once("transition clock matched");
                }));
        // The plugin is loaded later with a different ClassLoader. Match its live
        // clock and direct parent, never the lock screen clock or hidden host clock.
        hook(cl, TextView.class.getName(), "onAttachedToWindow", after(p -> {
            TextView clock = (TextView) p.thisObject;
            String type = clock.getClass().getName();
            if (HEADER_CLOCK.equals(type) || ControlCenter.LABEL.equals(type)) {
                ClassLoader loader = clock.getClass().getClassLoader();
                if (loader != null && loader != panelLoader) {
                    panelLoader = loader;
                    if (XposedHelpers.findClassIfExists(PanelSurface.DELEGATOR,loader) != materialApi) observeMaterial(loader);
                    hook(loader, ControlCenter.TILE, "showOrHideShadowLabel", boolean.class, new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam p) {
                            if (Boolean.TRUE.equals(p.args[0]) && ControlCenter.iconOnly((View) p.thisObject))
                                p.setResult(null);
                        }
                    });
                    hook(loader, ControlCenter.ICON_VIEW, "setIcon", ImageView.class, ControlCenter.STATE,
                            boolean.class, after(icon -> ControlCenter.cacheTileIcon((View) icon.thisObject,
                                    (ImageView) icon.args[0], icon.args[1])));
                    hook(loader, ControlCenter.PANEL, "dispatchTouchEvent", MotionEvent.class, new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam p) {
                            try {
                                if (ControlPages.handleTouch((View) p.thisObject, (MotionEvent) p.args[0]))
                                    p.setResult(true);
                            } catch (Throwable t) { failed("control center input", t); }
                        }
                    });
                    hook(loader, ControlPages.WINDOW, "dispatchTouchEvent", MotionEvent.class, new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam p) {
                            try {
                                if (ControlPages.windowTouch((View) p.thisObject, (MotionEvent) p.args[0]))
                                    p.setResult(true);
                            } catch (Throwable t) { failed("control page pull", t); }
                        }
                    });
                    hook(loader, ControlPages.SCROLLER, "onInterceptTouchEvent", MotionEvent.class,
                            after(touch -> {
                                if (ControlPages.keepNativeCardTouch((View) touch.thisObject)) touch.setResult(false);
                            }));
                    try { ShadeMotion.install(loader); }
                    catch (Throwable t) { failed("optional shade motion", t); }
                    hook(loader, ControlPages.WINDOW, "updateExpandedHeight", float.class,
                            after(window -> ControlPages.pulled(window.thisObject, (float) window.args[0])));
                    for (String endpoint : new String[]{"instantExpand", "instantCollapsed",
                            "collapseVivoQSCenterViewWithoutAnimate", "updateQSWindowViewExpandStateIfNeed"}) {
                        hook(loader, ControlPages.WINDOW, endpoint, after(window ->
                                ControlPages.pulled(window.thisObject,
                                        XposedHelpers.getFloatField(window.thisObject, "mExpandedHeight"))));
                    }
                    hook(loader, ControlPages.WINDOW, "onVisibilityChanged", View.class, int.class,
                            after(window -> {
                                if (window.args[0] == window.thisObject && (int) window.args[1] != View.VISIBLE)
                                    ControlPages.pulled(window.thisObject, 0f);
                            }));
                    hook(loader, ControlCenter.PANEL, "onShowQsPanelAnim", int.class,
                            after(panel -> ControlPages.secondary((View) panel.thisObject, false)));
                    hook(loader, ControlCenter.PANEL, "onHideQsPanelAnim", int.class,
                            after(panel -> ControlPages.secondary((View) panel.thisObject, true)));
                    // Dragging across the expansion threshold bypasses onShow/HideQsPanelAnim.
                    hook(loader, ControlCenter.PANEL, "runEnterAppearAnimation", boolean.class,
                            after(panel -> ControlPages.appearing((View) panel.thisObject, true)));
                    hook(loader, ControlCenter.PANEL, "runExitAppearAnimation", float.class,
                            after(panel -> ControlPages.appearing((View) panel.thisObject, false)));
                    // Both normal collapse and hideImmediately call the editor's own setter.
                    hook(loader, ControlCenter.EDITOR, "setCustomizing", boolean.class,
                            after(editor -> ControlPages.editing((View) XposedHelpers.getObjectField(
                                    editor.thisObject, "mQsPanel"), (boolean) editor.args[0])));
                    hook(loader, ControlCenter.LAYOUT, "onLayout", boolean.class, int.class, int.class,
                            int.class, int.class, new XC_MethodHook() {
                                @Override protected void beforeHookedMethod(MethodHookParam p) {
                                    try {
                                        ControlCenter.SliderOrder order = ControlCenter.SliderOrder.begin((ViewGroup) p.thisObject);
                                        if (order != null) p.setObjectExtra("iqoo.sliders", order);
                                    } catch (Throwable t) { failed("slider positions", t); }
                                }

                                @Override protected void afterHookedMethod(MethodHookParam p) {
                                    try {
                                        if (p.getObjectExtra("iqoo.sliders") instanceof ControlCenter.SliderOrder order)
                                            order.restore();
                                        if (p.hasThrowable()) return;
                                        String change = ControlCenter.apply((ViewGroup) p.thisObject);
                                        if (change != null) once(change);
                                    } catch (Throwable t) { failed("onLayout", t); }
                                }
                            });
                }
            }
            if (!HEADER_CLOCK.equals(type)) return;
            clock.post(() -> {
                try {
                    if (!clock.isAttachedToWindow() || !(clock.getParent() instanceof View parent)
                            || !HEADER.equals(parent.getClass().getName()) || clock.getId() == View.NO_ID
                            || !"header_clock".equals(clock.getResources().getResourceEntryName(clock.getId()))) return;
                    styleClock(clock, false);
                    once("shade clock styled");
                } catch (Throwable t) { failed("header clock", t); }
            });
        }));
        hook(cl, NETWORK + "VivoNetworkSpeedView", "onAttachedToWindow", after(p -> {
            View speed = (View) p.thisObject;
            View root = statusBar(speed);
            if (root == null) return;
            if ("shade".equals(surface(root))) ControlHeader.bind(root);
            speed.setVisibility(View.GONE);
            once(surface(root) + " speed hidden");
        }));
        hook(cl, NETWORK + "VivoNetworkSpeedView", "isIconVisible", after(p -> {
            if (statusBar((View) p.thisObject) != null) p.setResult(false);
        }));

        String policy = SYSTEM + ".statusbar.phone.PhoneStatusBarPolicy";
        hook(cl, policy, "init", after(p -> {
            Object controller = XposedHelpers.getObjectField(p.thisObject, "mLocationController");
            refreshLocation(controller);
            once("location state initialized");
        }));
        hook(cl, policy, "onLocationActiveChanged", boolean.class, after(p ->
                refreshLocation(XposedHelpers.getObjectField(p.thisObject, "mLocationController"))));
        hook(cl, SYSTEM + ".statusbar.policy.LocationControllerImpl$H", "locationSettingsChanged", after(p ->
                refreshLocation(XposedHelpers.getObjectField(p.thisObject, "this$0"))));
        String split = "com.vivo.systemui.splitQsStatusBar.VivoSplitQsStatusBarContainer";
        hook(cl, "com.vivo.systemui.serviceAndPermission.VivoFrontServiceView", "updatePrivacyDescription",
                after(p -> RunningService.descriptionChanged((View) p.thisObject)));
        hook(cl, "com.vivo.systemui.serviceAndPermission.VivoFrontServiceView", "onNumberOfPackagesChanged",
                int.class, after(p -> RunningService.countChanged((View) p.thisObject, (int) p.args[0])));
        hook(cl, split, "updateResources", after(p -> ControlHeader.resources((View) p.thisObject)));
        hook(cl, split, "onFinishInflate", after(p -> {
            View plane = find((View) p.thisObject, "vivo_split_qs_airplane");
            if (plane instanceof ImageView) plane.setTag(PLANE, Boolean.TRUE);
            ControlHeader.bind(find((View) p.thisObject, "vivo_split_qs_status_icons_container"));
        }));
        hook(cl, NETWORK + "VivoVolteIcon", "updateMobileVolte", int.class, int.class, after(p -> {
            View badge = (View) p.thisObject;
            if (badge.getTag(ControlHeader.HD) == Boolean.TRUE) ControlHeader.collapseHd(badge);
        }));
        hook(cl, SYSTEM + ".statusbar.StatusBarIconView", "set", "com.android.internal.statusbar.StatusBarIcon", after(p -> {
            View icon = (View) p.thisObject;
            if (icon.getParent() instanceof ViewGroup group && group.getTag(HomeStatus.BOUND) != null) syncStatus();
        }));
        hook(cl, SYSTEM + ".statusbar.StatusBarIconView", "isIconVisible", after(p -> {
            View icon = (View) p.thisObject;
            if (HomeStatus.moved(icon) || staleLocation(icon)) p.setResult(false);
        }));
        hook(cl, SYSTEM + ".statusbar.StatusBarIconView", "onDraw", Canvas.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    ImageView icon = (ImageView) p.thisObject;
                    if (!hasSize(icon) || icon.getDrawable() == null || XposedHelpers.callMethod(icon, "getNotification") != null) return;
                    View root = statusBar(icon);
                    if (root == null) return;
                    // A newly arriving notification can temporarily animate all
                    // status icons. The selected focus glyph belongs beside the
                    // clock even while its source slot reports an alpha below 1.
                    if (HomeStatus.moved(icon) || staleLocation(icon)) {
                        p.setResult(null);
                        return;
                    }
                    StatusGlyph glyph = glyphOf(icon);
                    if (glyph == null) return;
                    float appear = XposedHelpers.getFloatField(icon, "mIconAppearAmount");
                    if (appear <= 0f) return;
                    int color = XposedHelpers.getIntField(icon, "mDecorColor");
                    if (Color.alpha(color) == 0) color = clockTint(root);
                    Canvas canvas = (Canvas) p.args[0];
                    int save = canvas.save();
                    try {
                        canvas.scale(appear, appear, icon.getWidth() / 2f, icon.getHeight() / 2f);
                        drawers.get().glyph(canvas, icon, glyph, color);
                    } finally { canvas.restoreToCount(save); }
                    p.setResult(null);
                    once(surface(root) + " glyph " + glyph.name());
                } catch (Throwable t) { failed("status glyph", t); }
            }
        });
        hook(cl, SYSTEM + ".statusbar.phone.StatusIconContainer", "calculateIconTranslations", after(p -> {
            ViewGroup container = (ViewGroup) p.thisObject;
            View root = statusBar(container);
            if (container.getTag(HomeStatus.BOUND) != null) syncStatus();
            if (root != null && NetworkRow.closeGap(container)) once(surface(root) + " SIM gap closed");
        }));
        // Both the regular and the theme update paths pass the actual level here.
        hook(cl, NETWORK + "VivoMobileSignal", "setLevel", int.class, boolean.class, after(p -> {
            int level = (int) p.args[0];
            mark((View) p.thisObject, SIGNAL, level >= 0 && level <= 4 ? level : null);
        }));
        hook(cl, WIFI_TASK, "run", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                // run() clears this flag immediately after setImageResource().
                try {
                    if (XposedHelpers.getBooleanField(p.thisObject, "iconViewVisibleStateChanged"))
                        p.setObjectExtra("iqoo.wifi.changed", Boolean.TRUE);
                } catch (Throwable t) { failed("wifi flag", t); }
            }
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable() || p.getObjectExtra("iqoo.wifi.changed") == null) return;
                View icon = null;
                try {
                    icon = (View) XposedHelpers.getObjectField(p.thisObject, "$iconView");
                    Object state = XposedHelpers.getObjectField(p.thisObject, "$iconState");
                    int id = XposedHelpers.getIntField(state, "icon");
                    String name = id == 0 ? "" : icon.getResources().getResourceEntryName(id);
                    Integer level = switch (name) {
                        case "vivo_wifi_signal_0" -> 0;
                        case "vivo_wifi_signal_1" -> 1;
                        case "vivo_wifi_signal_2" -> 2;
                        case "vivo_wifi_signal_3" -> 3;
                        default -> null;
                    };
                    mark(icon, WIFI, level);
                } catch (Throwable t) {
                    if (icon != null) mark(icon, WIFI, null);
                    failed("wifi resource", t);
                }
            }
        });
        // AnimatedImageView inherits onDraw. Unrelated images only need tag checks.
        hook(cl, ImageView.class.getName(), "onDraw", Canvas.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                ImageView icon = (ImageView) p.thisObject;
                Object base = icon.getTag(ControlCenter.GROUP_BG);
                if (base != null) {
                    try {
                        if (ControlCenter.ConnectionCard.drawBase(icon, (Canvas) p.args[0], base)) p.setResult(null);
                    } catch (Throwable t) { failed("connection base", t); }
                    return;
                }
                if (icon.getTag(ControlCenter.ICON) != null) {
                    try {
                        if (drawers.get().control((Canvas) p.args[0], icon)) p.setResult(null);
                    } catch (Throwable t) { failed("control symbol", t); }
                    return;
                }
                if (icon.getTag(PLANE) == Boolean.TRUE) {
                    try {
                        View root = statusBar(icon);
                        if (root != null && hasSize(icon) && icon.getDrawable() != null) {
                            drawers.get().glyph((Canvas) p.args[0], icon, StatusGlyph.AIRPLANE, clockTint(root));
                            p.setResult(null);
                        }
                    } catch (Throwable t) { failed("shade plane", t); }
                    return;
                }
                if (icon.getTag(NetworkRow.SUPPRESS) == Boolean.TRUE) {
                    p.setResult(null);
                    return;
                }
                Object signal = icon.getTag(SIGNAL);
                Object wifi = icon.getTag(WIFI);
                if (!(signal instanceof Integer) && !(wifi instanceof Integer)) return;
                try {
                    View root = statusBar(icon);
                    if (root == null || icon.getDrawable() == null || !hasSize(icon)) return;
                    Canvas canvas = (Canvas) p.args[0];
                    int save = canvas.save();
                    try {
                        if (icon.getTag(NetworkRow.COMBINED) instanceof Integer pair) {
                            drawers.get().dualSignal(canvas, icon, pair / 5, pair % 5, clockTint(root));
                            once(surface(root) + " dual signal drawn");
                        } else if (icon.getTag(NetworkRow.TYPE) instanceof Drawable type && !type.getBounds().isEmpty()) {
                            drawers.get().networkType(canvas, icon, type);
                            once(surface(root) + " network type drawn");
                        } else if (signal instanceof Integer) drawers.get().signal(canvas, icon, (int) signal, clockTint(root));
                        else drawers.get().wifi(canvas, icon, (int) wifi, clockTint(root));
                    } finally { canvas.restoreToCount(save); }
                    p.setResult(null);
                    once(surface(root) + (signal != null ? " signal drawn" : " wifi drawn"));
                } catch (Throwable t) { failed("network icon", t); }
            }
        });
        hook(cl, "com.vivo.systemui.battery.VivoBatteryIconBaseView", "onAttachedToWindow", after(p -> {
            View icon = (View) p.thisObject;
            if (BATTERY.equals(icon.getClass().getName()) && statusBar(icon) != null) sizeBattery(icon);
        }));
        hook(cl, SYSTEM + ".battery.BatteryMeterView", "scaleBatteryMeterViews", after(p -> refreshMeter((View) p.thisObject)));
        hook(cl, BATTERY, "onDraw", Canvas.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                ImageView icon = (ImageView) p.thisObject;
                View root = statusBar(icon);
                if (root == null || !hasSize(icon)) return;
                boolean drawn = false;
                try {
                    int level = XposedHelpers.getIntField(icon, "mBatteryLevel");
                    if (level > 100) level = Math.round(level / 100f);
                    level = Math.max(0, Math.min(100, level));
                    if (level < 0 || level > 100 || XposedHelpers.getBooleanField(icon, "mIsBatteryStateUnknown")) return;
                    boolean charging = XposedHelpers.getBooleanField(icon, "mInCharge")
                            && XposedHelpers.getBooleanField(icon, "mCharging");
                    Object chargeMode = XposedHelpers.getObjectField(icon, "mBatteryChargeMode");
                    String mode = String.valueOf(chargeMode);
                    boolean fastCharging = charging && (mode.endsWith("FLASH_CHARGE_MODE")
                            || mode.endsWith("ENGINE_CHARGE_MODE"));
                    boolean saver = XposedHelpers.getBooleanField(icon, "mIsPowerSave");
                    int tint = batteryTint(root, icon);
                    Canvas canvas = (Canvas) p.args[0];
                    int save = canvas.save();
                    try {
                        if (ControlHeader.expandedMeter(root, icon)) {
                            drawers.get().panelBattery.draw(canvas, icon.getWidth(), icon.getHeight(),
                                    level, charging, fastCharging, saver, tint, ControlHeader.of(root).percent());
                        } else {
                            if (BAR.equals(root.getClass().getName()))
                                BatteryFlight.home(icon, level, charging, fastCharging, saver, tint);
                            drawers.get().battery(canvas, icon, level, charging, fastCharging, saver, tint);
                        }
                    }
                    finally { canvas.restoreToCount(save); }
                    p.setResult(null);
                    drawn = true;
                    once(surface(root) + " battery drawn");
                    once(surface(root) + " charge mode " + mode);
                    if (fastCharging) once(surface(root) + " fast charge bolt drawn");
                } catch (Throwable t) { failed("battery icon", t); }
                finally {
                    icon.setTag(INNER_DRAWN, drawn ? Boolean.TRUE : null);
                    if (icon.getParent() instanceof View meter) syncPercent(meter, icon, drawn);
                }
            }
        });
        // The meter can recreate its external label without redrawing the image.
        hook(cl, SYSTEM + ".battery.BatteryMeterView", "updateShowPercent", after(p -> refreshMeter((View) p.thisObject)));
        hook(cl, SYSTEM + ".battery.BatteryMeterView", "updatePercentText", after(p -> refreshMeter((View) p.thisObject)));
        hook(cl, "com.vivo.systemui.battery.VivoBatteryMeterView", "updateBatteryStyle", after(p -> refreshMeter((View) p.thisObject)));
        log(errors == 0 ? "all hooks registered" : "registration failures=" + errors);
    }

    static StatusGlyph glyphOf(View icon) {
        Object info = XposedHelpers.callMethod(icon, "getStatusBarIcon");
        if (info == null || XposedHelpers.callMethod(icon, "getNotification") != null) return null;
        if (XposedHelpers.getObjectField(info, "icon") instanceof Icon res
                && res.getType() == Icon.TYPE_RESOURCE && SYSTEM.equals(res.getResPackage())) {
            try {
                StatusGlyph glyph = StatusGlyph.forResource(icon.getResources().getResourceEntryName(res.getResId()));
                if (glyph != null) return glyph == StatusGlyph.BLUETOOTH && !bluetoothConnected() ? null : glyph;
            } catch (android.content.res.Resources.NotFoundException ignored) {}
        }
        StatusGlyph glyph = StatusGlyph.forSlot((String) XposedHelpers.callMethod(icon, "getSlot"));
        return glyph == StatusGlyph.BLUETOOTH && !bluetoothConnected() ? null : glyph;
    }

    private static boolean bluetoothConnected() {
        try {
            android.bluetooth.BluetoothAdapter adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
            if (adapter == null || !adapter.isEnabled()) return false;
            int[] profiles = {android.bluetooth.BluetoothProfile.A2DP,
                    android.bluetooth.BluetoothProfile.HEADSET,
                    android.bluetooth.BluetoothProfile.HEARING_AID,
                    android.bluetooth.BluetoothProfile.LE_AUDIO};
            for (int profile : profiles)
                if (adapter.getProfileConnectionState(profile) == android.bluetooth.BluetoothProfile.STATE_CONNECTED)
                    return true;
        } catch (RuntimeException ignored) { }
        return false;
    }

    private boolean staleLocation(View icon) {
        return locationOff && glyphOf(icon) == StatusGlyph.LOCATION && statusBar(icon) != null;
    }

    private void refreshLocation(Object controller) {
        boolean off = !(boolean) XposedHelpers.callMethod(controller, "isLocationEnabled");
        boolean changed = locationOff != off;
        locationOff = off;
        locating = !off && (boolean) XposedHelpers.callMethod(controller, "isLocationActive");
        TextView clock = homeClock.get();
        if (clock == null) return;
        clock.post(() -> {
            if (homeClock.get() != clock) return;
            if (changed && clock.getTag(HomeStatus.BOUND) instanceof HomeStatus row) row.refreshSlots();
            syncStatus();
        });
    }

    private void syncStatus() {
        TextView clock = homeClock.get();
        if (clock == null || !(clock.getTag(HomeStatus.BOUND) instanceof HomeStatus row) || row.pending) return;
        row.pending = true;
        clock.post(() -> {
            row.pending = false;
            try {
                if (homeClock.get() != clock || !clock.isAttachedToWindow()) return;
                StatusGlyph shown = row.update(locating);
                TextView copy = transitionClock.get();
                if (copy != null && copy.isAttachedToWindow()) ClockFace.setIndicator(copy, shown);
                if (shown != null) once("home clock indicator " + shown);
            } catch (Throwable t) { failed("clock indicator", t); }
        });
    }

    private void sizeBattery(View icon) {
        ViewGroup.LayoutParams params = icon.getLayoutParams();
        if (params == null) return;
        float density = icon.getResources().getDisplayMetrics().density;
        int width = BatteryFace.slotWidth(density), height = BatteryFace.slotHeight(density);
        if (ControlHeader.expandedMeter(statusBar(icon), icon)) {
            width = PanelBattery.width(density);
            height = PanelBattery.height(density);
        }
        if (params.width == width && params.height == height) return;
        params.width = width;
        params.height = height;
        icon.setLayoutParams(params);
        once("battery slot " + width + "x" + height);
    }

    private void refreshMeter(View meter) {
        if (statusBar(meter) == null) return;
        View icon = (View) XposedHelpers.getObjectField(meter, "mBatteryIconView");
        if (icon != null && BATTERY.equals(icon.getClass().getName())) {
            sizeBattery(icon);
            icon.invalidate();
        }
        syncPercent(meter, icon, hasInnerNumber(icon));
    }

    private static boolean hasInnerNumber(View icon) {
        return icon != null && icon.getTag(INNER_DRAWN) == Boolean.TRUE && icon.getVisibility() == View.VISIBLE;
    }

    private void syncPercent(View meter, View icon, boolean hide) {
        // Only collapse a label after its replacement was painted. Never change
        // settings or force the native mPercentInner field. Layout changes are posted.
        try {
            if (meter.getTag(WATCH_METER) == null) {
                View.OnLayoutChangeListener watcher = (v, l, t, r, b, ol, ot, or, ob) -> {
                    try {
                        View current = (View) XposedHelpers.getObjectField(v, "mBatteryIconView");
                        syncPercent(v, current, hasInnerNumber(current));
                    } catch (Throwable e) { failed("meter layout", e); }
                };
                meter.setTag(WATCH_METER, watcher);
                meter.addOnLayoutChangeListener(watcher);
            }
            View label = (View) XposedHelpers.getObjectField(meter, "mBatteryPercentView");
            if (label == null || (hide ? label.getVisibility() != View.VISIBLE : label.getTag(HIDDEN_PERCENT) == null)) return;
            meter.post(() -> {
                try {
                    if (label.getParent() != meter || XposedHelpers.getObjectField(meter, "mBatteryIconView") != icon) return;
                    if (hide != hasInnerNumber(icon)) return;
                    if (hide && statusBar(meter) != null && label.getVisibility() == View.VISIBLE) {
                        label.setTag(HIDDEN_PERCENT, Boolean.TRUE);
                        label.setVisibility(View.GONE);
                    } else if (!hide && label.getTag(HIDDEN_PERCENT) != null) {
                        label.setTag(HIDDEN_PERCENT, null);
                        label.setVisibility(View.VISIBLE);
                    }
                } catch (Throwable t) { failed("battery label", t); }
            });
        } catch (Throwable t) { failed("battery label", t); }
    }

    private static void styleClock(TextView clock, boolean compact) {
        Typeface font = Build.VERSION.SDK_INT >= 28
                ? Typeface.create(Typeface.SANS_SERIF, 650, false) : Typeface.DEFAULT_BOLD;
        clock.setTypeface(font);
        clock.setFontFeatureSettings("'tnum' 1, 'kern' 0");
        clock.setLetterSpacing(0f);
        ClockFace.install(clock);
        if (compact) ClockFace.compact(clock);
    }

    private void mark(View view, int key, Integer level) {
        if (java.util.Objects.equals(view.getTag(key), level)) return;
        view.setTag(key, level);
        if (level != null && view.getTag(NETWORK_ROW) == null) {
            View.OnAttachStateChangeListener listener = new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {
                    try {
                        View root = statusBar(v);
                        if (root != null) NetworkRow.watch(root, v, key == WIFI);
                    } catch (Throwable t) { failed("network row", t); }
                }
                @Override public void onViewDetachedFromWindow(View v) { NetworkRow.detach(v); }
            };
            view.setTag(NETWORK_ROW, listener);
            view.addOnAttachStateChangeListener(listener);
            if (view.isAttachedToWindow()) listener.onViewAttachedToWindow(view);
        }
        view.invalidate();
    }

    private static boolean hasSize(View icon) { return icon.getWidth() > 0 && icon.getHeight() > 0; }

    private static int batteryTint(View root, ImageView icon) {
        if (root.getTag(CLOCK) instanceof TextView clock) {
            if (icon.getTag(CLOCK_TINT_WATCH) == null && icon.isAttachedToWindow()) {
                ClockTintWatch watch = new ClockTintWatch(clock, icon);
                icon.setTag(CLOCK_TINT_WATCH, watch);
            }
            int color = clock.getCurrentTextColor();
            if (Color.alpha(color) != 0) return color;
        }
        int nativeColor = XposedHelpers.getIntField(icon, "mTextColor");
        return Color.alpha(nativeColor) == 0 ? Color.WHITE : nativeColor;
    }

    // A clock tint change can happen without any battery event. Invalidate only
    // the meter, on the same traversal, and release the listener on detach.
    private static final class ClockTintWatch implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        final TextView clock;
        final View icon;
        int last;

        ClockTintWatch(TextView clock, View icon) {
            this.clock = clock;
            this.icon = icon;
            last = clock.getCurrentTextColor();
            icon.addOnAttachStateChangeListener(this);
            icon.getViewTreeObserver().addOnPreDrawListener(this);
        }

        @Override public boolean onPreDraw() {
            int color = clock.getCurrentTextColor();
            if (color != last) {
                last = color;
                icon.invalidate();
            }
            return true;
        }

        @Override public void onViewDetachedFromWindow(View v) {
            ViewTreeObserver tree = v.getViewTreeObserver();
            if (tree.isAlive()) tree.removeOnPreDrawListener(this);
            v.removeOnAttachStateChangeListener(this);
            v.setTag(CLOCK_TINT_WATCH, null);
        }

        @Override public void onViewAttachedToWindow(View v) { }
    }

    private static int clockTint(View root) {
        Object clock = root.getTag(CLOCK);
        return clock instanceof TextView ? ((TextView) clock).getCurrentTextColor() : Color.WHITE;
    }

    static View find(View root, String name) {
        int id = root.getResources().getIdentifier(name, "id", SYSTEM);
        return id == 0 ? null : root.findViewById(id);
    }

    static String surface(View root) {
        String type = root.getClass().getName();
        return BAR.equals(type) ? "home" : LOCK.equals(type) ? "lock" : "shade";
    }

    private View statusBar(View view) {
        if (splitIconsId == 0) {
            int id = view.getResources().getIdentifier("vivo_split_qs_status_icons_container", "id", SYSTEM);
            splitIconsId = id == 0 ? View.NO_ID : id;
        }
        while (view != null) {
            String type = view.getClass().getName();
            if (BAR.equals(type) || LOCK.equals(type)) return view;
            if (splitIconsId != View.NO_ID && view.getId() == splitIconsId
                    && "androidx.constraintlayout.widget.ConstraintLayout".equals(type)) return view;
            view = view.getParent() instanceof View ? (View) view.getParent() : null;
        }
        return null;
    }

    private interface Action { void run(XC_MethodHook.MethodHookParam param); }

    private XC_MethodHook after(Action action) {
        return new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable()) return;
                try { action.run(p); } catch (Throwable t) { failed(p.method.getName(), t); }
            }
        };
    }

    private void observeMaterial(ClassLoader loader) {
        hook(loader, PanelSurface.DELEGATOR, "setMaterial", View.class, int.class, int.class,
                after(paint -> PanelSurface.assigned((View) paint.args[0], (int) paint.args[1], (int) paint.args[2])));
    }

    /** Observe notification card availability without changing drawing or interaction. */
    private void observeNotificationCards(ClassLoader loader) {
        if (notificationObserverRegistered) return;
        if (XposedHelpers.findClassIfExists(ACTIVATABLE_NOTIFICATION, loader) == null) {
            once("notification card class absent");
            return;
        }
        notificationObserverRegistered = true;
        hook(loader, ACTIVATABLE_NOTIFICATION, "onAttachedToWindow", after(p -> {
            int count = ++notificationCardHits;
            if (count <= 3 || count % 10 == 0)
                log("notification card class hit count=" + count);
        }));
        once("notification card observer registered");
    }

    private void hook(ClassLoader cl, String owner, String name, Object... args) {
        try {
            if (XposedHelpers.findAndHookMethod(owner, cl, name, args) == null)
                throw new IllegalStateException("empty registration");
        } catch (Throwable t) {
            errors++;
            log("hook failed " + owner + "." + name + ": " + t);
        }
    }

    private void failed(String what, Throwable t) { once(what + " failed: " + t.getClass().getSimpleName()); }
    private synchronized void once(String message) { if (logged.add(message)) log(message); }
    private static void log(String message) { XposedBridge.log("IQOO-iOS [Phase1-v" + BuildConfig.VERSION_CODE + "] " + message); }
}
