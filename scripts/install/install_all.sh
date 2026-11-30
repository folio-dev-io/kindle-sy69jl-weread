#!/usr/bin/env bash
# 完整安装流程：装微信读书 1.0.0 + 启动器，并授予必要权限。
#
# 前置条件：
#   1. 已有 shell 命令通道（UART 或 adb）
#   2. 电脑上起了 HTTP 服务：python -m http.server 8000
#   3. weread-1.0.0.apk 与 weread-starter.apk 放在该目录
#   4. 设备与电脑在同一网段
#
# 用法：
#   ./install_all.sh <PC_IP> [APK_DIR]
#
# 注意：本脚本不下载、不分发任何 APK，需自备。

set -e

PC_IP="${1:?用法: ./install_all.sh <PC_IP> [APK_DIR]}"
APK_DIR="${2:-.}"

WEREAD="$APK_DIR/weread-1.0.0.apk"
LAUNCHER="$APK_DIR/weread-starter.apk"

for f in "$WEREAD" "$LAUNCHER"; do
    [ -f "$f" ] || { echo "缺少 $f"; exit 1; }
done

echo "===== 1. 安装微信读书 ====="
SIZE=$(stat -c%s "$WEREAD" 2>/dev/null || stat -f%z "$WEREAD")
echo "size=$SIZE (应为 27479161)"
adb shell sh /data/local/tmp/install_apk_streaming.sh "http://$PC_IP:8000/$(basename "$WEREAD")" "$SIZE"

echo "===== 2. 安装启动器 ====="
adb install -r "$LAUNCHER"

echo "===== 3. 授予权限 ====="
adb shell pm grant com.kindleboot.launcher android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.kindleboot.launcher SYSTEM_ALERT_WINDOW allow

echo "===== 4. 拉起桌面 ====="
adb shell am start -n com.kindleboot.launcher/.HomeActivity

echo
echo "完成。请冷启动验证："
echo "  - 桌面出现"
echo "  - 1.2 s 后微信读书自动打开"
echo "  - 右上角悬浮「桌面」按钮存在"
echo "  - USB ADB 自动恢复（等 100 秒）"
