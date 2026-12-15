package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * iOS 27 状态栏图标绘制器 —— "原位改绘":
 * 读原生控件自身的真值字段(电量/信号/状态),在原控件的画布上原位画 iOS 样式图标。
 * 不做任何布局移动/位置修改,图标位置与动画完全跟随原生。
 */
public class IosIconDrawer {

    /** 信号强度真值(来自 VivoMobileSignal.setLevel hook),0..4 */
    public static volatile int signalLevel = 0;

    /** WiFi 可见状态(来自 ModernStatusBarWifiView.setVisibleState hook) */
    public static volatile int wifiState = 0;

    /** 最近的绘制上下文(供 hook 间传递) */
    public static volatile Pending pending = null;

    /** 单个图标绘制时需要的真值快照 */
    public static class Truth {
        public int signalLevel = -1;
        public int batteryLevel = -1;
        public boolean pluggedIn = false;
        public int batteryMax = 100;
        public String kind; // "signal" | "wifi" | "battery" | "unknown"
        public boolean wifiConnected = false;
    }

    /** 一次绘制暂存(由 onDraw hook before 写入,after 读取) */
    public static class Pending {
        public final String cls;
        public final Truth truth;
        public Pending(String cls, Truth truth) {
            this.cls = cls;
            this.truth = truth;
        }
    }

    /**
     * 从原生控件自身字段读真值(反射,失败静默回退)。
     */
    public static Truth readTruth(View v) {
        Truth t = new Truth();
        String cn = v.getClass().getName();
        try {
            if (cn.contains("VivoMobileSignal") || cn.contains("MobileSignal")) {
                t.kind = "signal";
                t.signalLevel = readIntField(v, "mDisplayLevel", -1);
                if (t.signalLevel < 0) t.signalLevel = readIntField(v, "mTargetLevel", -1);
                if (t.signalLevel < 0) t.signalLevel = signalLevel;
                t.signalLevel = Math.max(0, Math.min(4, t.signalLevel));
            } else if (cn.contains("BatteryIconView")) {
                // vivo 三个电池样式子类(VivoCir/Hor/VerBatteryIconView):
                // 真值在 VivoBatteryIconBaseView 上 —— mBatteryLevel/mPluggedIn/mCharging
                t.kind = "battery";
                t.batteryLevel = readIntField(v, "mBatteryLevel", -1);
                if (t.batteryLevel < 0) t.batteryLevel = readIntField(v, "mLevel", -1);
                t.pluggedIn = readBoolField(v, "mPluggedIn", false)
                        || readBoolField(v, "mCharging", false)
                        || readBoolField(v, "mCharged", false);
                if (t.batteryLevel < 0) t.batteryLevel = 50;
                t.batteryLevel = Math.max(0, Math.min(100, t.batteryLevel));
            } else if (cn.contains("BatteryMeterView")) {
                // 容器类回退分支(BatteryMeterView 自身也有 mLevel/mPluggedIn):
                // 现在不主动 hook 它,保留以兼容未来目标变化
                t.kind = "battery";
                t.batteryLevel = readIntField(v, "mLevel", -1);
                if (t.batteryLevel < 0) t.batteryLevel = readIntField(v, "mBatteryLevel", -1);
                t.pluggedIn = readBoolField(v, "mPluggedIn", false)
                        || readBoolField(v, "mCharging", false)
                        || readBoolField(v, "mCharged", false);
                if (t.batteryLevel < 0) t.batteryLevel = 50;
                t.batteryLevel = Math.max(0, Math.min(100, t.batteryLevel));
            } else {
                t.kind = "unknown";
            }
        } catch (Throwable e) {
            t.kind = "unknown";
        }
        return t;
    }

    /**
     * 在原控件的画布上画 iOS 样式图标。kind 决定画什么。
     */
    public static void drawIos(View v, Canvas canvas) {
        Truth t = (pending != null) ? pending.truth : readTruth(v);
        if (t == null) return;
        float w = v.getWidth(), h = v.getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f, cy = h / 2f;
        // 图标主色:浅色(wallpaper 亮时 iOS 是黑,这里先固定白,后续接主题)
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.FILL);

        switch (t.kind) {
            case "signal":
                drawSignalBars(canvas, p, w, h, t.signalLevel);
                break;
            case "battery":
                drawBatteryPill(canvas, p, w, h, t);
                break;
            case "wifi":
                drawWifiArc(canvas, p, w, h, t.wifiConnected);
                break;
            default:
                break; // 未知:不动(避免画错)
        }
    }

    /** iOS 风格信号:4 条竖条,左低右高,顶部圆角接近三角形 */
    private static void drawSignalBars(Canvas canvas, Paint p, float w, float h, int level) {
        int n = 4;
        float gap = w * 0.06f;
        float totalGap = gap * (n - 1);
        float bw = (w - totalGap) / n;
        float baseY = h * 0.92f;
        float[] heights = { h * 0.28f, h * 0.45f, h * 0.62f, h * 0.80f };
        for (int i = 0; i < n; i++) {
            float x0 = i * (bw + gap);
            float top = baseY - heights[i];
            RectF r = new RectF(x0, top, x0 + bw, baseY);
            if (i < level) {
                canvas.drawRoundRect(r, bw * 0.4f, bw * 0.4f, p);
            } else {
                // 未达满格:画轮廓
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, bw * 0.14f));
                canvas.drawRoundRect(r, bw * 0.4f, bw * 0.4f, p);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }

    /** iOS 风格电池:胶囊外壳 + 按电量填充 + 右端小正极 */
    private static void drawBatteryPill(Canvas canvas, Paint p, float w, float h, Truth t) {
        float bodyW = w * 0.78f;
        float bodyH = h * 0.68f;
        float bodyX = 0, bodyY = (h - bodyH) / 2f;
        float radius = bodyH / 2f;
        RectF body = new RectF(bodyX, bodyY, bodyX + bodyW, bodyY + bodyH);

        // 外壳(描边) —— iOS 26+ 实心胶囊边框
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, h * 0.10f));
        p.setColor(0xFFFFFFFF);
        canvas.drawRoundRect(body, radius, radius, p);

        // 正极小凸起
        float tipW = w * 0.08f, tipH = bodyH * 0.32f;
        canvas.drawRoundRect(new RectF(bodyX + bodyW, (h - tipH) / 2f,
                bodyX + bodyW + tipW, (h + tipH) / 2f), tipW / 2f, tipW / 2f, p);

        // 电量填充
        float level = t.batteryLevel / 100f;
        float pad = p.getStrokeWidth() * 1.1f;
        RectF fill = new RectF(bodyX + pad, bodyY + pad,
                bodyX + pad + (bodyW - 2 * pad) * level, bodyY + bodyH - pad);
        if (fill.width() > 0) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(t.pluggedIn ? 0xFF4CD964 : (t.batteryLevel <= 20 ? 0xFFFF3B30 : 0xFFFFFFFF));
            canvas.drawRoundRect(fill, Math.max(1f, radius - pad), Math.max(1f, radius - pad), p);
        }
    }

    /** iOS 风格 WiFi:3 段弧 + 底部实心点 */
    private static void drawWifiArc(Canvas canvas, Paint p, float w, float h, boolean connected) {
        if (!connected) {
            p.setStyle(Paint.Style.FILL);
            canvas.drawCircle(w / 2f, h * 0.82f, Math.max(1.5f, w * 0.06f), p);
            return;
        }
        float cx = w / 2f, cy = h * 0.62f;
        float r0 = h * 0.10f, r1 = h * 0.30f, r2 = h * 0.50f, r3 = h * 0.70f;
        Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(0xFFFFFFFF);
        // 画 3 段同心弧:张角约 105°,斜向左上
        float start = 145f; // 起始角(度),让弧朝左上张开
        float sweep = 70f;
        arc.setStrokeWidth(Math.max(2f, h * 0.10f));
        for (float r : new float[]{r3, r2, r1}) {
            RectF b = new RectF(cx - r, cy - r, cx + r, cy + r);
            canvas.drawArc(b, start, sweep, false, arc);
        }
        p.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, h * 0.88f, Math.max(1.5f, w * 0.05f), p);
    }

    // ---- 反射小工具 ----
    private static int readIntField(View v, String name, int def) {
        try {
            Object val = de.robv.android.xposed.XposedHelpers.getObjectField(v, name);
            return val instanceof Number ? ((Number) val).intValue() : def;
        } catch (Throwable t) {
            return def;
        }
    }

    private static boolean readBoolField(View v, String name, boolean def) {
        try {
            Object val = de.robv.android.xposed.XposedHelpers.getObjectField(v, name);
            return val instanceof Boolean ? (Boolean) val : def;
        } catch (Throwable t) {
            return def;
        }
    }
}