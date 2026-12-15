package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.view.View;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * iQOO Z9 Turbo (vivo / OriginOS 6, Android 16) → iOS 27 状态栏
 * Phase1 v5:"原位改绘"——不隐藏原生控件、不加覆盖层;
 * hook 原生图标控件的 onDraw,把原生绘制平移出可视区,读控件自身字段的真值,
 * 在原位置、原尺寸画 iOS 样式图标。位置/动画/可见性完全跟随原生(主题思路)。
 */
public class MainHook implements IXposedHookLoadPackage {

    static final String TAG = "IQOO-iOS";
    static final String PKG_SYSTEMUI = "com.android.systemui";
    static final String HK = "[Phase1-v5] ";

    // 绘制进行中标记(WeakHashMap 防止把 tag 槽位占给系统)
    private static final java.util.WeakHashMap<View, Boolean> IN_FLIGHT =
            new java.util.WeakHashMap<>();

    // 每个 hook 首次触发的日志标记
    private static volatile boolean logBatt = false, logSig = false, logWifi = false;

    // hook 注册失败计数:让 "all hooks registered" 只在整个注册零失败时输出
    private static volatile int hookErrors = 0;

    // 幂等标记:用按键 tag(不占默认 tag 槽位,避免与 SystemUI 既有 tag 冲突)
    private static final int TAG_KEY_IOS = 0x1F00A000;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!PKG_SYSTEMUI.equals(lpparam.packageName)) return;
        log(HK + "SystemUI loaded, hooking...");

        try {
            // 根状态栏视图:时钟 iOS 化 + 隐藏通知图标区(用户已确认时钟字体满意)
            Class<?> psbv = XposedHelpers.findClass(
                    "com.android.systemui.statusbar.phone.PhoneStatusBarView", lpparam.classLoader);
            XposedBridge.hookAllMethods(psbv, "onFinishInflate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        applyIosStatusBar((View) param.thisObject);
                    } catch (Throwable t) {
                        log(HK + "onFinishInflate apply failed: " + t);
                    }
                }
            });
            log(HK + "hooked PhoneStatusBarView.onFinishInflate");
        } catch (Throwable t) {
            hookErrors++;
            log(HK + "no PhoneStatusBarView: " + t);
        }

        // 电池:真正画电池的是三个 vivo 电池样式子类(各自重写 onDraw,按 status_bar_battery_style 选一个生效):
        // VivoCirBatteryIconView / VivoHorBatteryIconView / VivoVerBatteryIconView → 原位画 iOS 胶囊
        hookInPlace(lpparam.classLoader, "com.vivo.systemui.battery.VivoCirBatteryIconView", "BatteryIconView");
        hookInPlace(lpparam.classLoader, "com.vivo.systemui.battery.VivoHorBatteryIconView", "BatteryIconView");
        hookInPlace(lpparam.classLoader, "com.vivo.systemui.battery.VivoVerBatteryIconView", "BatteryIconView");

        // 信号:钩 AnimatedImageView.onDraw(接收者限定 VivoMobileSignal),原位画 iOS 4 条
        hookInPlace(lpparam.classLoader, "com.android.systemui.statusbar.AnimatedImageView", "VivoMobileSignal");

        // 信号真值:setLevel 转存(供绘制)
        try {
            Class<?> vms = XposedHelpers.findClass(
                    "com.vivo.systemui.statusbar.network.VivoMobileSignal", lpparam.classLoader);
            XposedBridge.hookAllMethods(vms, "setLevel", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Object lv = param.args[0];
                        if (lv instanceof Integer) {
                            int v = (Integer) lv;
                            IosIconDrawer.signalLevel = Math.max(0, Math.min(4, v));
                        }
                    } catch (Throwable ignore) {}
                }
            });
            log(HK + "hooked VivoMobileSignal.setLevel → truth bridge");
        } catch (Throwable t) {
            hookErrors++;
            log(HK + "no VivoMobileSignal: " + t);
        }

        // WiFi:新管线是容器视图(FrameLayout),onDraw 不拦截子图标;本轮只追踪状态,
        // 让原生 WiFi 图标按真值显示(不造假值),样式 iOS 化留到下一轮绑 binding 子视图。
        try {
            Class<?> wifiV = XposedHelpers.findClass(
                    "com.android.systemui.statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView",
                    lpparam.classLoader);
            XposedBridge.hookAllMethods(wifiV, "setVisibleState", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    IosIconDrawer.wifiState = (param.args[0] instanceof Integer)
                            ? (Integer) param.args[0] : IosIconDrawer.wifiState;
                    if (!logWifi) { logWifi = true; log(HK + "wifi setVisibleState → " + IosIconDrawer.wifiState); }
                }
            });
            XposedBridge.hookAllMethods(wifiV, "setIslandState", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (!logWifi) { logWifi = true; log(HK + "wifi islandState → " + param.args[0]); }
                }
            });
            log(HK + "hooked ModernStatusBarWifiView state");
        } catch (Throwable t) {
            hookErrors++;
            log(HK + "no ModernStatusBarWifiView: " + t);
        }

        log(HK + "all hooks registered" + (hookErrors > 0 ? " (errors=" + hookErrors + ")" : ""));
    }

    /**
     * hook 指定类的 onDraw:before 平移画布把原生绘制移出可视区,
     * after 还原并读真值原位画 iOS 样式。
     * classNameHint 用类名(而非 instanceof)圈定接收者,可命中继承来的 onDraw。
     */
    private void hookInPlace(ClassLoader cl, String className, final String hint) {
        try {
            final Class<?> cls = XposedHelpers.findClass(className, cl);
            XposedBridge.hookAllMethods(cls, "onDraw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Object self = param.thisObject;
                    if (!(self instanceof View)) return;
                    View v = (View) self;
                    if (!v.getClass().getName().contains(hint)) return;
                    if (v.getWidth() <= 0 || v.getHeight() <= 0) return;
                    synchronized (IN_FLIGHT) {
                        if (IN_FLIGHT.containsKey(v)) return;
                        IN_FLIGHT.put(v, Boolean.TRUE);
                    }
                    Canvas c = (Canvas) param.args[0];
                    IosIconDrawer.pending =
                            new IosIconDrawer.Pending(v.getClass().getName(), IosIconDrawer.readTruth(v));
                    c.save();
                    c.translate(v.getWidth() * 3f, 0); // 原生绘制平移出可视区
                    markFired(hint);
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object self = param.thisObject;
                    if (!(self instanceof View)) return;
                    View v = (View) self;
                    if (!v.getClass().getName().contains(hint)) return;
                    synchronized (IN_FLIGHT) {
                        if (!IN_FLIGHT.containsKey(v)) return;
                        IN_FLIGHT.remove(v);
                    }
                    try {
                        Canvas c = (Canvas) param.args[0];
                        c.restore();                       // 还原坐标
                        IosIconDrawer.drawIos(v, c);       // 原位画 iOS 样式
                    } catch (Throwable ignore) {}
                    IosIconDrawer.pending = null;
                }
            });
            log(HK + "hookInPlace enabled: " + className);
        } catch (Throwable t) {
            hookErrors++;
            log(HK + "hookInPlace fail " + className + ": " + t);
        }
    }

    private void markFired(String hint) {
        if ("BatteryIconView".equals(hint) && !logBatt) { logBatt = true; log(HK + "battery onDraw redraw fired"); }
        if ("VivoMobileSignal".equals(hint) && !logSig) { logSig = true; log(HK + "signal onDraw redraw fired"); }
    }

    /** 时钟 iOS 化 + 隐藏通知图标区(保持 v3 已验证行为) */
    private void applyIosStatusBar(View phoneSB) {
        if (phoneSB.getTag(TAG_KEY_IOS) != null) return; // 幂等
        int vc = 0;
        try {
            android.content.Context ctx = phoneSB.getContext();
            int idClock = ctx.getResources().getIdentifier("clock", "id", PKG_SYSTEMUI);
            View clock = phoneSB.findViewById(idClock);
            if (clock instanceof android.widget.TextView) {
                android.widget.TextView tv = (android.widget.TextView) clock;
                tv.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
                tv.setTextSize(17f);
                tv.setIncludeFontPadding(false);
                tv.setEms(5);
                vc++;
            }
            int idNotif = ctx.getResources().getIdentifier("notification_icon_area", "id", PKG_SYSTEMUI);
            View notif = phoneSB.findViewById(idNotif);
            if (notif != null) { notif.setVisibility(View.GONE); vc++; }
            phoneSB.setTag(TAG_KEY_IOS, "applied");
            log(HK + "applyIosStatusBar ok, changes=" + vc);
        } catch (Throwable t) {
            log(HK + "applyIosStatusBar failed: " + t);
        }
    }

    static void log(String msg) {
        try {
            XposedBridge.log(TAG + " " + msg);
        } catch (Throwable t) {
            android.util.Log.d(TAG, msg);
        }
    }
}