package com.kindleboot.launcher;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 同时写 logcat 与外部私有目录的落盘日志。
 *
 * 动机（第 24 阶段）：本机 ro.logd.size 仅 64K，微信读书启动瞬间的日志洪峰会把
 * BOOT_COMPLETED 前后的记录整段冲掉，导致开机自举链条无法事后复核。
 * 落盘路径 /sdcard/Android/data/com.kindleboot.launcher/files/boot.log 无需任何权限，
 * 可直接 adb pull 查看。
 *
 * 所有异常一律吞掉：日志失败绝不能影响开机主流程。
 */
final class BootLog {

    private static final String FILE = "boot.log";
    private static final long MAX_BYTES = 96 * 1024;

    private BootLog() {
    }

    static void i(String tag, Context c, String msg) {
        Log.i(tag, msg);
        append(c, tag + " " + msg);
    }

    static void w(String tag, Context c, String msg) {
        Log.w(tag, msg);
        append(c, tag + " W " + msg);
    }

    private static void append(Context c, String s) {
        if (c == null) {
            return;
        }
        try {
            File dir = c.getExternalFilesDir(null);
            if (dir == null) {
                return;
            }
            if (!dir.exists() && !dir.mkdirs()) {
                return;
            }
            File f = new File(dir, FILE);
            if (f.exists() && f.length() > MAX_BYTES) {
                File bak = new File(dir, FILE + ".1");
                if (bak.exists()) {
                    bak.delete();
                }
                f.renameTo(bak);
            }
            String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
                    .format(new Date()) + " " + s + "\n";
            FileOutputStream out = new FileOutputStream(f, true);
            try {
                out.write(line.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }
}
