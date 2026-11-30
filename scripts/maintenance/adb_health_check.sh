#!/usr/bin/env bash
# ADB / 启动器健康检查。
#
# 用法：./adb_health_check.sh
# 判据说明见 docs/13-usb-maintenance.md：
#   - 不能只看 PID 0252（开机早期有 1.4 秒假 0252）
#   - 以 adb devices 能连上、init.svc.adbd=running 为准

ADB="${ADB:-adb}"
PKG="com.kindleboot.launcher"
LOG="/sdcard/Android/data/$PKG/files/boot.log"

echo "===== adb devices ====="
"$ADB" devices

echo
echo "===== adb 属性 ====="
echo -n "init.svc.adbd       = "; "$ADB" shell getprop init.svc.adbd
echo -n "sys.usb.config      = "; "$ADB" shell getprop sys.usb.config
echo -n "persist.sys.usb.cfg = "; "$ADB" shell getprop persist.sys.usb.config
echo -n "adb_enabled         = "; "$ADB" shell settings get global adb_enabled

echo
echo "===== 启动器版本与权限 ====="
"$ADB" shell dumpsys package "$PKG" | grep -E "versionName|versionCode|WRITE_SECURE" | head -10

echo
echo "===== 开机落盘日志（最近 10 行）====="
"$ADB" shell cat "$LOG" 2>/dev/null | tail -10 || echo "(没有 boot.log：启动器可能没被拉起)"

echo
echo "===== 悬浮窗触摸区 ====="
"$ADB" shell dumpsys window windows | grep -o "mTouchableRegion=SkRegion(([0-9]*,[0-9]*,[0-9]*,[0-9]*))" | head -5
