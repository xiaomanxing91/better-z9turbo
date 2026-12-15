package com.iqoo.iostheme;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** 极简占位界面:证明模块已安装、可启动。Phase 1 再做真正的开关面板。 */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setPadding(dp(16), dp(16), dp(16), dp(16));
        tv.setTextSize(15);
        tv.setText(
                "iQOO iOS Theme 模块\n\n" +
                "模块已安装。请在 LSPosed 管理器中启用它,并勾选作用域:\n" +
                "· com.android.systemui(必选)\n" +
                "· com.android.settings(可选)\n\n" +
                "启用后重启 SystemUI(或重启手机)生效。\n\n" +
                "Phase 0:链路验证版,日志见 logcat tag IQOO-iOS。");
        setContentView(tv);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}