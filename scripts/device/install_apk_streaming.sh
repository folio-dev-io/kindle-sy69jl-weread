#!/system/bin/sh
# 在设备上执行：从 HTTP 源流式安装 APK，不落地文件。
#
# 用法（设备侧 shell）：
#   sh install_apk_streaming.sh http://192.0.2.10:8000/app.apk 12345678
#
# 参数：
#   $1 = APK 的 URL
#   $2 = APK 的字节数（必须精确）
#
# 依赖 busybox 的 wget（带 -q 静默，否则进度条会刷爆串口）。

set -e

URL="$1"
SIZE="$2"

if [ -z "$URL" ] || [ -z "$SIZE" ]; then
    echo "usage: sh install_apk_streaming.sh <url> <size_bytes>"
    exit 1
fi

echo "[1/3] install-create -S $SIZE"
OUT=$(pm install-create -r -S "$SIZE")
echo "$OUT"
SID=$(echo "$OUT" | sed 's/.*\[\([0-9]*\)\].*/\1/')
if [ -z "$SID" ]; then
    echo "!! 无法解析 session id"
    exit 1
fi
echo "session=$SID"

echo "[2/3] streaming..."
busybox wget -q -O - "$URL" | pm install-write -S "$SIZE" "$SID" base -

echo "[3/3] commit"
if pm install-commit "$SID"; then
    echo "OK"
else
    echo "!! commit 失败，清理 session"
    pm install-abandon "$SID" || true
    exit 1
fi
