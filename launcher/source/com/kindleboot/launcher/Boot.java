package com.kindleboot.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * 开机完成后拉起微信读书，并恢复 USB ADB。
 *
 * 执行顺序刻意保持「微信读书优先」：先 launch（与 v1.0 完全一致，该路径已连续两次冷启动验证通过），
 * 再把 ADB 恢复丢到独立线程。ADB 失败绝不影响阅读器启动。
 */
public class Boot extends BroadcastReceiver {

    static final String TAG = "KindleAdbBootstrap";

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent == null ? "" : intent.getAction();

        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(a)
                || "android.intent.action.QUICKBOOT_POWERON".equals(a);

        if (boot) {
            // 先建立桌面任务，再由桌面拉起微信读书：
            // 这样「微信读书 → 连按两次返回 → 桌面」才有落点。
            boolean shown = showHome(c);
            if (!shown) {
                Starter.launch(c);   // 桌面起不来时兜底，直接进阅读器
            }
            BootLog.i(TAG, c, "BOOT_COMPLETED home=" + shown + " -> adb bootstrap scheduled");
            AdbBootstrap.schedule(c);
        } else if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            // 覆盖安装后：只重启阅读器，不碰 ADB——此时 adbd 很可能正被我们用来安装，
            // 做 0→1 会把这条连接自己掐断。
            Log.i(TAG, "MY_PACKAGE_REPLACED: launch only, skip adb bootstrap");
            Starter.launch(c);
        }
    }

    private static boolean showHome(Context c) {
        try {
            Intent i = new Intent(c, HomeActivity.class);
            i.putExtra(HomeActivity.EXTRA_AUTO_WEREAD, true);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            Log.i(TAG, "boot: HomeActivity shown, weread will auto-launch");
            BootLog.i(TAG, c, "boot: HomeActivity shown, weread will auto-launch");
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "boot: HomeActivity failed -> " + t);
            return false;
        }
    }
}
