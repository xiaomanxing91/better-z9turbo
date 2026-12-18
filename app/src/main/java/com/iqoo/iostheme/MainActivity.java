package com.iqoo.iostheme;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.CompletableFuture;

/** Module previews and controls. */
public class MainActivity extends Activity {
    // Keep a single request across Activity recreation. Accessed on the UI thread.
    private static CompletableFuture<SystemUiRestart.Result> restartRequest;
    private Button restartButton;
    private TextView restartStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView page = new ScrollView(this);
        page.setBackgroundColor(0xff0b0b0d);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(16), dp(18), dp(36));
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        page.addView(body);
        label(body, "状态栏图标", 26, 0xffffffff);
        label(body, "iQOO iOS Theme   /   v" + BuildConfig.VERSION_CODE + "     ·     深浅色预览", 14, 0xffa6a7af);
        addRestartControl(body);
        Button editLayout = new Button(this);
        editLayout.setText("自定义控制中心布局");
        editLayout.setOnClickListener(v -> LayoutEditor.show(this));
        body.addView(editLayout);
        Button simLabels = new Button(this);
        simLabels.setText("双卡标识");
        simLabels.setOnClickListener(v -> SimLabelEditor.show(this));
        body.addView(simLabels);
        for (boolean dark : new boolean[]{true, false}) {
            View grid = new View(this) {
                final BatteryFace battery = new BatteryFace();
                final int[] samples = {25, 96, 63, 100, 15, 54};
                final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                final Path path = new Path();
                final StatusGlyph[] icons = StatusGlyph.values();
                @Override protected void onDraw(Canvas c) {
                    int tint = dark ? 0xfff7f7fa : 0xff19191b;
                    float row = getHeight() / 4f;
                    float cell = getWidth() / 9f;
                    for (int i=0; i<icons.length; i++) {
                        icons[i].paint(c, paint, path, (i%9+.5f)*cell, (i/9+.5f)*row,
                                Math.min(cell*.6f,dp(20)), tint);
                    }
                    float slot = getWidth() / (float) samples.length;
                    for (int i = 0; i < samples.length; ++i) {
                        int save = c.save();
                        float density = getResources().getDisplayMetrics().density;
                        float w = BatteryFace.slotWidth(density), h = BatteryFace.slotHeight(density);
                        c.translate(slot * (i + .5f) - w / 2, row * 3.5f - h / 2);
                        battery.draw(c, w, h, samples[i], i < 2, i == 1, i == 5, tint);
                        c.restoreToCount(save);
                    }
                }
            };
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(20));
            bg.setColor(dark ? 0xff222226 : 0xfff3f4f8);
            grid.setBackground(bg);
            grid.setContentDescription(dark ? "深色图标示例" : "浅色图标示例");
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,dp(168));
            params.topMargin = dp(12);
            body.addView(grid, params);
        }
        label(body,"电池示例依次为普通充电 25%、快充 96%、未充电 63%、满电、低电量和省电模式。",13,0xffa6a7af);
        label(body,"双卡与电量",18,0xffffffff);
        label(body,"控制中心第一行显示默认数据卡和电量，第二行显示另一张卡和闹钟等状态。双卡标识默认隐藏，可在上方自定义。",14,0xffc0c1c9);
        label(body,"控制中心 · 布局示意（配色跟随系统）",18,0xffffffff);
        addConnectionPreview(body);
        label(body,"点加号编辑，长按电源键打开系统菜单。点四小圆展开连接卡，点空白收起。点按或上下滑动右侧图标切换常用、音乐和连接页。",14,0xffc0c1c9);
        label(body,"启用模块",18,0xffffffff);
        label(body,"覆盖安装后，先在 LSPosed 中关闭并重新启用本模块，确认已勾选「系统界面」，再回到这里点「重启系统界面」。",14,0xffc0c1c9);
        setContentView(page);
    }

    private void addConnectionPreview(LinearLayout body) {
        View preview = new View(this) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path path = new Path();
            final ConnectionGeometry card = ConnectionGeometry.of(462, 462, 161);
            final ControlSymbol[] shortcuts = {ControlSymbol.FLASHLIGHT, ControlSymbol.TIMER,
                    ControlSymbol.RECORD, ControlSymbol.SCANNER, ControlSymbol.CALCULATOR,
                    ControlSymbol.CAMERA, ControlSymbol.DARK, ControlSymbol.BATTERY};

            @Override protected void onDraw(Canvas c) {
                int save = c.save();
                float scale = Math.min(getWidth() / 994f, getHeight() / 462f);
                c.translate((getWidth() - 994 * scale) / 2, (getHeight() - 462 * scale) / 2);
                c.scale(scale, scale);
                paint.setColor(0xff242427);
                c.drawRoundRect(0, 0, 462, 462, 108, 108, paint);
                circle(c, card.left(), card.upper(), card.large(), ControlSymbol.AIRPLANE, false);
                circle(c, card.right(), card.upper(), card.large(), ControlSymbol.SHARE, false);
                circle(c, card.left(), card.lower(), card.large(), ControlSymbol.WIFI, true);
                circle(c, card.right(), card.lower(), card.small(), ControlSymbol.CELLULAR, true);
                circle(c, card.farSmall(), card.lower(), card.small(), ControlSymbol.BLUETOOTH, false);
                circle(c, card.right(), card.lowerSmall(), card.small(), ControlSymbol.HOTSPOT, false);
                circle(c, card.farSmall(), card.lowerSmall(), card.small(), ControlSymbol.MORE, false);
                for (int i = 0; i < shortcuts.length; i++) {
                    boolean on = i >= 6;
                    float x = 598 + i % 3 * 165, y = 75 + i / 3 * 156;
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(on ? 0xfff5f5f7 : 0xff46464a);
                    c.drawCircle(x, y, 70, paint);
                    shortcuts[i].paint(c, paint, path, x, y, 74, on ? 0xff17171a : 0xffffffff, on);
                }
                c.restoreToCount(save);
            }

            void circle(Canvas c, int x, int y, int side, ControlSymbol glyph, boolean on) {
                float r = side / 2f;
                ConnectionFace.draw(c,paint,x+r,y+r,side,glyph,on,side>150?.44f:.55f);
            }
        };
        preview.setContentDescription("连接卡和八个快捷键的静态示例");
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(150));
        params.topMargin = dp(12);
        body.addView(preview, params);
    }

    private void addRestartControl(LinearLayout body) {
        restartButton = new Button(this);
        restartButton.setText(R.string.restart_system_ui);
        restartButton.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.restart_system_ui)
                .setMessage(R.string.restart_confirm_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.restart_confirm, (dialog, which) -> restartSystemUi())
                .show());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(12);
        body.addView(restartButton, params);

        restartStatus = new TextView(this);
        restartStatus.setTextSize(13);
        restartStatus.setTextColor(0xffc0c1c9);
        restartStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        restartStatus.setVisibility(View.GONE);
        body.addView(restartStatus);
        if (restartRequest != null && !restartRequest.isDone()) showRestartStatus(restartRequest);
    }

    private void restartSystemUi() {
        if (restartRequest != null && !restartRequest.isDone()) return;
        restartRequest = CompletableFuture.supplyAsync(SystemUiRestart::run,
                work -> new Thread(work, "restart-system-ui").start());
        showRestartStatus(restartRequest);
    }

    private void showRestartStatus(CompletableFuture<SystemUiRestart.Result> request) {
        restartButton.setEnabled(false);
        restartStatus.setVisibility(View.VISIBLE);
        restartStatus.setText(R.string.restart_in_progress);
        request.whenComplete((result, error) -> runOnUiThread(() -> {
            if (isDestroyed() || restartRequest != request) return;
            restartButton.setEnabled(true);
            restartStatus.setText(error != null || result == null ? R.string.restart_failed : switch (result) {
                case RESTARTED -> R.string.restart_finished;
                case ROOT_UNAVAILABLE -> R.string.restart_root_unavailable;
                case PROCESS_NOT_FOUND -> R.string.restart_no_process;
                case WAITING_FOR_SYSTEM_UI -> R.string.restart_awaiting_system_ui;
                case TIMED_OUT -> R.string.restart_timed_out;
                case FAILED -> R.string.restart_failed;
            });
        }));
    }

    private void label(LinearLayout body, String text, int size, int color) {
        TextView label = new TextView(this);
        label.setPadding(0,dp(size >= 18 ? 18 : 7),0,0);
        label.setText(text);
        label.setTextColor(color);
        label.setTextSize(size);
        if (size >= 18) label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        body.addView(label);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
