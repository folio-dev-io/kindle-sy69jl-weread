package com.kindleboot.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;

/**
 * 极简启动器：被点击或被开机广播拉起时，立即打开微信读书并结束自己。
 */
public class Starter extends Activity {

    static final String WEREAD_PKG = "com.tencent.weread.eink";
    static final String WEREAD_ACT = "com.tencent.weread.LauncherActivity";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        launch(this);
        finish();
    }

    static void launch(Context c) {
        Intent i = null;
        try {
            PackageManager pm = c.getPackageManager();
            i = pm.getLaunchIntentForPackage(WEREAD_PKG);
        } catch (Throwable t) {
            i = null;
        }
        if (i == null) {
            i = new Intent(Intent.ACTION_MAIN);
            i.setClassName(WEREAD_PKG, WEREAD_ACT);
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            c.startActivity(i);
        } catch (Throwable t) {
            // 微信读书未安装或被禁用时静默失败，避免开机崩溃弹窗
        }
    }
}
