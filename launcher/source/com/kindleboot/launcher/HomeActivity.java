package com.kindleboot.launcher;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 极简墨水屏桌面。
 * 黑白配色、无动画、大块可点区域，适配 600x800 E Ink。
 */
public class HomeActivity extends Activity {

    private static final String WEREAD_PKG = "com.tencent.weread.eink";
    private static final String WEREAD_ACT = "com.tencent.weread.LauncherActivity";
    private static final String SYS_PKG = "com.android.systemui";
    private static final String SYS_HOME = "com.android.systemui.statusbar.phone.E3osLauncherActivity";

    /** 开机时由 Boot 接收器传入：进桌面后自动打开微信读书 */
    static final String EXTRA_AUTO_WEREAD = "auto_weread";

    private final Handler handler = new Handler();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        // 顶部 100dp 避开 Kindle 系统常驻 tab 栏（约 90px）
        root.setPadding(dp(26), dp(100), dp(26), dp(24));

        TextView tip = new TextView(this);
        tip.setText("微信读书里点右上角「桌面」小按钮即可回到本页");
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tip.setTextColor(Color.BLACK);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, 0, 0, dp(16));
        root.addView(tip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        root.addView(makeButton("微信读书", 44, new View.OnClickListener() {
            public void onClick(View v) {
                launchWeread();
            }
        }), weightParams(3.2f));

        root.addView(makeSpacer(dp(16)));

        root.addView(makeButton("Kindle 图书馆", 26, new View.OnClickListener() {
            public void onClick(View v) {
                launchKindleHome();
            }
        }), weightParams(1.1f));

        root.addView(makeSpacer(dp(14)));

        root.addView(makeButton("重启微信读书", 26, new View.OnClickListener() {
            public void onClick(View v) {
                restartWeread();
            }
        }), weightParams(1.1f));

        setContentView(root);

        // 开机路径：由桌面自己拉起微信读书，保证「微信读书 → 双击返回 → 桌面」闭环成立
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_AUTO_WEREAD, false)) {
            handler.postDelayed(new Runnable() {
                public void run() {
                    launchWeread();
                }
            }, 1200);
        }
    }

    private TextView makeButton(String text, int sp, View.OnClickListener listener) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(Color.BLACK);
        tv.setGravity(Gravity.CENTER);
        tv.setClickable(true);
        tv.setFocusable(true);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(Color.WHITE);
        g.setStroke(dp(2), Color.BLACK);
        tv.setBackgroundDrawable(g);
        tv.setOnClickListener(listener);
        return tv;
    }

    private View makeSpacer(int h) {
        View v = new View(this);
        v.setBackgroundColor(Color.WHITE);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, h));
        return v;
    }

    private LinearLayout.LayoutParams weightParams(float w) {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, w);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void launchWeread() {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(WEREAD_PKG, WEREAD_ACT));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "启动失败: " + t.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void launchKindleHome() {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            i.setComponent(new ComponentName(SYS_PKG, SYS_HOME));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "启动失败", Toast.LENGTH_LONG).show();
        }
    }

    private void restartWeread() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            am.killBackgroundProcesses(WEREAD_PKG);
        } catch (Throwable ignored) {
        }
        handler.postDelayed(new Runnable() {
            public void run() {
                launchWeread();
            }
        }, 1200);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 桌面在前台时不需要悬浮入口
        try {
            stopService(new Intent(this, FloatService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // 离开桌面（进微信读书 / Kindle 图书馆）时挂上常驻入口
        try {
            startService(new Intent(this, FloatService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onBackPressed() {
        // 桌面不响应返回键，避免误退出
    }
}
