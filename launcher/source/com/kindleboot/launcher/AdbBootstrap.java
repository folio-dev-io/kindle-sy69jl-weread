package com.kindleboot.launcher;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;

/**
 * 冷启动后恢复 USB ADB。
 *
 * 背景（第 17 阶段取证结论）：
 *   Amazon 的 init.fosflags.sh 每次开机都会调用 adb_cd.sh，因 ro.build.tags=release-keys
 *   返回 "closed"，随后 unset_adb_persistent_property() 把 persist.sys.usb.config 里的 adb
 *   摘掉。UsbDeviceManager 以 persist.sys.usb.config 是否含 adb 作为 mAdbEnabled 初值，
 *   且只在 Settings.Global.ADB_ENABLED 发生 notifyChange 时才由 AdbSettingsObserver 下发
 *   新的 USB 配置。因此 adb_enabled 虽然持久为 1，也无人触发 adbd 启动。
 *
 * 第 18 阶段实测修正（重要）：
 *   Settings.Global.putInt() 在 Android 5.1 走 ContentProvider.call() 快速路径
 *   （SettingsProvider.call 的 CALL_METHOD_PUT_GLOBAL 分支），该分支检查的是
 *   android.permission.WRITE_SETTINGS，并且还要求 AppOps OP_WRITE_SETTINGS 放行，
 *   否则「静默返回 null」——看似成功、实际没写。实测报错：
 *       SecurityException: Permission denial: writing to settings requires
 *       android.permission.WRITE_SETTINGS
 *   而 ContentResolver.update(content://settings/global/<name>) 走 checkWritePermissions()，
 *   检查的是 android.permission.WRITE_SECURE_SETTINGS，且没有 AppOps 拦截。
 *   本类因此改用 update() 路径。
 *
 * 另一个实测推论：SQLite 的 UPDATE 不比较新旧值，SettingsProvider.update() 只要
 * count > 0 就会 sendNotify(uri)。所以即便 adb_enabled 已经是 1，再 update 一次 "1"
 * 也能触发 AdbSettingsObserver，正常路径无需先落到 0（避免 USB 白白闪断一次）。
 *
 * 安全约束（第 18 阶段任务书）：
 *   - adbd 已在运行则跳过，避免覆盖安装时打断正在使用的 adb 连接；
 *   - 0→1 兜底路径用循环重试，保证最终值一定回到 1，绝不会卡在 0；
 *   - 任何异常都吞掉并记日志，绝不影响微信读书启动（调用方在此之前已 launch）。
 */
public class AdbBootstrap {

    static final String TAG = "KindleAdbBootstrap";

    /** 在独立线程执行，不占用 BroadcastReceiver 的 10 秒窗口。 */
    static void schedule(final Context ctx) {
        final Context app = (ctx.getApplicationContext() != null)
                ? ctx.getApplicationContext() : ctx;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    BootLog.i(TAG, app, "thread start");
                    doBootstrap(app);
                } catch (Throwable tr) {
                    BootLog.w(TAG, app, "fatal: " + tr);
                }
            }
        }, "adb-bootstrap");
        t.setDaemon(true);
        t.start();
    }

    private static void doBootstrap(Context c) {
        final long t0 = System.currentTimeMillis();
        final ContentResolver cr = c.getContentResolver();

        int before = -1;
        try {
            before = Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, -1);
        } catch (Throwable t) {
            Log.e(TAG, "read adb_enabled failed: " + t);
        }
        String adbd0 = prop("init.svc.adbd", "?");
        Log.i(TAG, "START adb_enabled=" + before + " adbd=" + adbd0);
        BootLog.i(TAG, c, "START adb_enabled=" + before + " adbd=" + adbd0);

        if ("running".equals(adbd0)) {
            BootLog.i(TAG, c, "adbd already running -> skip");
            return;
        }

        // 第 0 步（第 19 阶段新增）：在 adbd 启动之前写入 TCP 端口，
        // 这样 adbd 起来时同时监听 USB 与 TCP 5555，装回前框、拆掉 USB 线后
        // 仍可通过 Wi-Fi 维护。service.adb.tcp.port 属 shell_prop 类型，
        // untrusted_app 域可能被 SELinux 拒绝，故写入后必须读回校验。
        enableTcpAdb();

        // 第 1 步：直接写 1。SQLite 不做值比较，count>0 即触发 sendNotify。
        int rows = write(cr, 1);
        Log.i(TAG, "update 1 -> rows=" + rows);
        sleep(1600);

        // 第 2 步：若 adbd 仍未起来，制造一次真实的值变化再写回 1
        boolean up = "running".equals(prop("init.svc.adbd", "?"));
        if (!up) {
            BootLog.i(TAG, c, "adbd still down -> toggle 0/1");
            write(cr, 0);
            sleep(600);
            up = ensureOne(cr);
        }

        sleep(1200);

        int after = -1;
        try {
            after = Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, -1);
        } catch (Throwable t) { }
        String adbd = prop("init.svc.adbd", "?");
        String sysUsb = prop("sys.usb.config", "?");
        String perUsb = prop("persist.sys.usb.config", "?");
        String state = prop("sys.usb.state", "?");
        boolean success = "running".equals(adbd);

        Log.i(TAG, "END after=" + after + " adbd=" + adbd
                + " sys.usb=" + sysUsb + " persist.usb=" + perUsb
                + " state=" + state + " tcp.port=" + prop("service.adb.tcp.port", "-")
                + " success=" + success
                + " cost=" + (System.currentTimeMillis() - t0) + "ms");
        BootLog.i(TAG, c, "END after=" + after + " adbd=" + adbd
                + " sys.usb=" + sysUsb + " persist.usb=" + perUsb
                + " state=" + state + " success=" + success
                + " cost=" + (System.currentTimeMillis() - t0) + "ms");
    }

    /**
     * 第 19 阶段：开启 TCP ADB，使设备在拆掉 USB 线后仍可通过 Wi-Fi 维护。
     *
     * 必须在 adbd 启动前调用 —— adbd 启动时读取 service.adb.tcp.port，
     * 非 persist 属性，每次开机清零，所以必须由 Bootstrap 每次补写。
     *
     * 该属性在 /property_contexts 中为 u:object_r:shell_prop:s0，
     * shell 域可写（已实测），untrusted_app 域是否可写需实测；
     * SystemProperties.set() 在 SELinux 拒绝时不抛异常，因此写完读回校验。
     */
    private static void enableTcpAdb() {
        try {
            Class<?> clz = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method set = clz.getMethod("set", String.class, String.class);
            set.invoke(null, "service.adb.tcp.port", "5555");
            sleep(200);
            String v = prop("service.adb.tcp.port", "");
            if ("5555".equals(v)) {
                Log.i(TAG, "tcp.port set -> 5555 OK");
            } else {
                Log.w(TAG, "tcp.port set -> '" + v + "' (rejected, tcp adb unavailable)");
            }
        } catch (Throwable t) {
            Log.e(TAG, "tcp.port set failed: " + t);
        }
    }

    /** 反复写 1 直到 adbd 起来或次数用尽，保证不会把 adb_enabled 停在 0。 */
    private static boolean ensureOne(ContentResolver cr) {
        for (int i = 0; i < 4; i++) {
            write(cr, 1);
            sleep(800);
            if ("running".equals(prop("init.svc.adbd", "?"))) {
                Log.i(TAG, "adbd up on try " + i);
                return true;
            }
        }
        // 最后一次兜底，即使 adbd 判断失败也要让值回到 1
        write(cr, 1);
        return "running".equals(prop("init.svc.adbd", "?"));
    }

    /** 走 ContentResolver.update()，这条路径只校验 WRITE_SECURE_SETTINGS，无 AppOps 拦截。 */
    private static int write(ContentResolver cr, int value) {
        try {
            Uri uri = Settings.Global.getUriFor(Settings.Global.ADB_ENABLED);
            ContentValues v = new ContentValues();
            v.put(Settings.NameValueTable.VALUE, Integer.toString(value));
            int n = cr.update(uri, v, null, null);
            Log.i(TAG, "write " + value + " -> rows=" + n);
            return n;
        } catch (Throwable t) {
            Log.e(TAG, "write " + value + " failed: " + t);
            return -1;
        }
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (Throwable ig) { }
    }

    /**
     * android.os.SystemProperties 是 @hide，android.jar 里取不到，用反射读。
     * 读不到（SELinux 拒绝 / 类缺失）时返回默认值，不影响主流程。
     */
    private static String prop(String key, String def) {
        try {
            Class<?> clz = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method m = clz.getMethod("get", String.class, String.class);
            Object v = m.invoke(null, key, def);
            return (v instanceof String) ? (String) v : def;
        } catch (Throwable t) {
            return def;
        }
    }
}
