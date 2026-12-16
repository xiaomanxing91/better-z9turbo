package com.iqoo.iostheme;

import android.animation.ValueAnimator;
import android.view.View;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.XposedBridge;

/** Retune only the animator started synchronously by the native shade window. */
final class ShadeMotion {
    private record Scope(Object window, boolean appear) {}
    private static final ThreadLocal<Scope> active = new ThreadLocal<>();
    private static boolean installed;

    static synchronized void install(ClassLoader loader) {
        if (!installed) {
            XposedHelpers.findAndHookMethod(ValueAnimator.class, "start", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Scope scope = active.get();
                    if (scope == null || !ValueAnimator.areAnimatorsEnabled()) return;
                    try {
                        if (p.thisObject != XposedHelpers.getObjectField(scope.window, "mQSCenterAnimation")) return;
                        ValueAnimator animator = (ValueAnimator) p.thisObject;
                        long duration = animator.getDuration();
                        if (duration <= 0) return;
                        animator.setDuration(Math.min(520, Math.max(scope.appear ? 440 : 330, Math.round(duration * 1.15))));
                        animator.setInterpolator(PageMotion::shadeSpring);
                    } catch (RuntimeException | LinkageError ignored) { }
                }
            });
            installed = true;
        }
        bind(loader, "runAppearQSCenterAnimation", true);
        bind(loader, "runDisappearQSCenterAnimation", false, boolean.class);
        bind(loader, "runFlingQSCenterAnimation", false);
    }

    private static void bind(ClassLoader loader, String method, boolean appear, Object... types) {
        Object[] args = java.util.Arrays.copyOf(types, types.length + 1);
        args[types.length] = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                if (!(p.thisObject instanceof View v) || !ControlCenter.portrait(v)) return;
                p.setObjectExtra("shade.previous", active.get());
                p.setObjectExtra("shade.scoped", Boolean.TRUE);
                active.set(new Scope(v, appear));
            }
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.getObjectExtra("shade.scoped") != Boolean.TRUE) return;
                Scope previous = (Scope) p.getObjectExtra("shade.previous");
                if (previous == null) active.remove(); else active.set(previous);
            }
        };
        try { XposedHelpers.findAndHookMethod(ControlPages.WINDOW, loader, method, args); }
        catch (Throwable t) { XposedBridge.log("iQOO shade animation unavailable: " + method); }
    }
}
