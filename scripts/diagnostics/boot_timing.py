#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 logcat 文本推算每次开机的里程碑耗时。

原理：内核日志行里同时有墙钟时间与 uptime，取最后一条内核锚点反推
"内核 0 秒"对应的墙钟，再算 BOOT_COMPLETED / 显示点亮 / 各窗口的相对秒数。

用法：
    adb logcat -d -v time > boot6.txt
    python boot_timing.py boot6.txt [boot7.txt ...]

输出：
    file                   kernel0    BOOT_COMPL  显示点亮   桌面窗口   微信读书窗
"""
import datetime
import os
import re
import sys

kernel_re = re.compile(r"^(\d{2}-\d{2}) (\d{2}:\d{2}:\d{2}\.\d{3}) I/Kernel\s+\(\s*\d+\): \[\s*(\d+\.\d+)\]")
ts_re = re.compile(r"^(\d{2}-\d{2}) (\d{2}:\d{2}:\d{2}\.\d{3})")


def parse_ts(d, t):
    return datetime.datetime.strptime("2026-" + d + " " + t, "%Y-%m-%d %H:%M:%S.%f")


def analyze(path):
    anchors = []
    boot_completed = None
    display_on = None
    home_win = None
    weread_win = None

    with open(path, "r", errors="ignore") as f:
        for line in f:
            line = line.rstrip("\n")
            m = kernel_re.match(line)
            if m:
                try:
                    wall = parse_ts(m.group(1), m.group(2))
                except ValueError:
                    continue
                anchors.append((wall, float(m.group(3))))
                continue

            m = ts_re.match(line)
            if not m:
                continue
            try:
                wall = parse_ts(m.group(1), m.group(2))
            except ValueError:
                continue

            if boot_completed is None and "BOOT_COMPLETED;" in line:
                boot_completed = wall
            if display_on is None and "BOOT TIMEOUT: forcing display enabled" in line:
                display_on = wall
            if home_win is None and "kindleboot.launcher.HomeActivity_1_" in line:
                home_win = wall
            if weread_win is None and "com.tencent.weread.eink/com.tencent.weread.LauncherActivity_1_" in line:
                weread_win = wall

    if not anchors:
        return None
    wall, up = anchors[-1]
    k0 = wall - datetime.timedelta(seconds=up)

    def rel(t):
        return None if t is None else (t - k0).total_seconds()

    return {
        "file": os.path.basename(path),
        "kernel0": k0,
        "boot": rel(boot_completed),
        "display": rel(display_on),
        "home": rel(home_win),
        "weread": rel(weread_win),
    }


def fmt(v):
    return "-" if v is None else "%.1fs" % v


def main():
    files = sys.argv[1:]
    if not files:
        print(__doc__)
        return 1
    print("%-24s %-12s %-12s %-12s %-12s %-12s" %
          ("file", "kernel0", "BOOT_COMPL", "显示点亮", "桌面窗口", "微信读书窗"))
    for p in files:
        r = analyze(p)
        if not r:
            print("%-24s (没有内核锚点，无法推算)" % os.path.basename(p))
            continue
        print("%-24s %-12s %-12s %-12s %-12s %-12s" % (
            r["file"], r["kernel0"].strftime("%H:%M:%S"),
            fmt(r["boot"]), fmt(r["display"]), fmt(r["home"]), fmt(r["weread"])))
    return 0


if __name__ == "__main__":
    sys.exit(main())
