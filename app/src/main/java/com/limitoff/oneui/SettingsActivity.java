package com.limitoff.oneui;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

public class SettingsActivity extends Activity {

    private static final String PREFS = "conf";

    private static final String[][] ITEMS = new String[][]{
            {MainHook.K_AASA, "移除三星 AASA 策略限制", "绕过 ASKS / SafeInstall 安装拦截，自由安装系统级应用"},
            {MainHook.K_SIGN, "移除系统分区签名校验", "跳过系统 APK 签名校验，可修改并重签系统应用"},
            {MainHook.K_SHARED, "移除共享用户安装校验", "允许不同签名的应用加入同一 sharedUserId"},
            {MainHook.K_DOWNGRADE, "允许应用降级安装", "跳过 INSTALL_FAILED_VERSION_DOWNGRADE 检查"},
            {MainHook.K_SCREENSHOT, "禁用截图安全性检查", "移除窗口 FLAG_SECURE，允许截图与录屏"}
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, dp(28), pad, dp(28));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("LimitOff");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("OneUI 9 限制解除模块  ·  system_server");
        sub.setTextColor(Color.parseColor("#FF9AA0A6"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(4), 0, dp(20));
        root.addView(sub);

        for (String[] item : ITEMS) {
            root.addView(makeCard(prefs, item[0], item[1], item[2]));
        }

        TextView note = new TextView(this);
        note.setText("修改开关后重启手机生效。\n仅作用于系统框架（android / system_server），无需给其他应用勾选作用域。\n日志标签：LimitOff（可在 LSPosed 日志中查看）。");
        note.setTextColor(Color.parseColor("#FF9AA0A6"));
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setLineSpacing(dp(4), 1f);
        note.setPadding(dp(4), dp(18), dp(4), 0);
        root.addView(note);

        setContentView(scroll);
    }

    private View makeCard(SharedPreferences prefs, String key, String titleText, String summaryText) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(16);
        card.setPadding(p, p, p, p);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#FF1A1A1A"));
        bg.setCornerRadius(dp(18));
        card.setBackground(bg);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(12);
        card.setLayoutParams(cardLp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        texts.addView(title);

        TextView summary = new TextView(this);
        summary.setText(summaryText);
        summary.setTextColor(Color.parseColor("#FF9AA0A6"));
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        summary.setPadding(0, dp(4), dp(8), 0);
        texts.addView(summary);

        card.addView(texts);

        Switch sw = new Switch(this);
        sw.setChecked(prefs.getBoolean(key, true));
        sw.setOnCheckedChangeListener((buttonView, isChecked) ->
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(key, isChecked).apply());
        card.addView(sw);

        return card;
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
