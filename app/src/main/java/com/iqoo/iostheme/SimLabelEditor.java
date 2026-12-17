package com.iqoo.iostheme;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.widget.*;

final class SimLabelEditor {
    static final String FILE = "sim_labels", ENABLED = "enabled";
    static final int MAX = SimLabels.MAX;

    static SharedPreferences preferences(Context context) {
        try { return context.getSharedPreferences(FILE, Context.MODE_WORLD_READABLE); }
        catch (SecurityException ignored) { return context.getSharedPreferences(FILE, Context.MODE_PRIVATE); }
    }

    static void show(MainActivity a) {
        SharedPreferences prefs = preferences(a);
        LinearLayout form = new LinearLayout(a);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * a.getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad/2, pad, pad/2);
        Switch enabled = new Switch(a);
        enabled.setText("在控制中心显示双卡标识");
        enabled.setChecked(prefs.getBoolean(ENABLED,false));
        form.addView(enabled);
        TextView hint = new TextView(a);
        hint.setText("每张卡最多 4 个字，可只填一张。标识跟随卡槽，留空则隐藏。保存后重新下拉控制中心查看。");
        hint.setPadding(0,pad/2,0,pad/2);
        form.addView(hint);
        EditText[] labels = new EditText[2];
        for (int i=0; i<2; i++) {
            TextView title = new TextView(a);
            title.setText("SIM " + (i+1));
            form.addView(title);
            EditText field = labels[i] = new EditText(a);
            field.setId(android.view.View.generateViewId());
            title.setLabelFor(field.getId());
            field.setSingleLine(true);
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX)});
            field.setHint(i==0 ? "例如 工作" : "例如 生活");
            field.setText(prefs.getString("slot"+i,""));
            field.setEnabled(enabled.isChecked());
            form.addView(field);
        }
        enabled.setOnCheckedChangeListener((button,on) -> {
            for (EditText field : labels) field.setEnabled(on);
        });
        ScrollView scroll = new ScrollView(a);
        scroll.addView(form);
        new AlertDialog.Builder(a).setTitle("双卡标识").setView(scroll)
                .setNegativeButton("取消",null).setPositiveButton("保存",(dialog,which)->{
                    var edit = prefs.edit().putBoolean(ENABLED, enabled.isChecked());
                    for (int i=0; i<2; i++) edit.putString("slot"+i, labels[i].getText().toString().trim());
                    Toast.makeText(a,edit.commit() ? "已保存，请重新下拉控制中心" : "保存失败",Toast.LENGTH_LONG).show();
                }).show();
    }
}
