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
        label(body, "iQOO iOS Theme   /   v16     ·     深浅色预览", 14, 0xffa6a7af);
        addRestartControl(body);
        for (boolean dark : new boolean[]{true, false}) {
            View grid = new View(this) {
                final BatteryFace battery = new BatteryFace();
                final int[] samples = {25, 96, 96, 100, 15, 54};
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
        label(body,"电池示例依次为普通充电 25%、快充 96%、未充电 96%、满电、低电量和省电模式。",13,0xffa6a7af);
        label(body,"双卡与电量",18,0xffffffff);
        label(body,"上排是默认数据卡，下排是另一张卡。右上角下拉可查看各自的运营商。电池内显示实际电量。",14,0xffc0c1c9);
        label(body,"控制中心",18,0xffffffff);
        label(body,"竖屏时亮度在左，音量在右。下方圆形开关只显示图标，可在编辑页查看名称。",14,0xffc0c1c9);
        label(body,"启用模块",18,0xffffffff);
        label(body,"在 LSPosed 中启用模块并勾选「系统界面」，然后点上方按钮重新加载。若需要框架软重启，请使用 SukiSU Nova。",14,0xffc0c1c9);
        setContentView(page);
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
