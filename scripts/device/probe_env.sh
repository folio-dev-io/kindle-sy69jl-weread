#!/system/bin/sh
# 在设备上执行：一次性采集环境信息，用于判断这台机器是否适用本项目。
# 输出请自行脱敏（序列号、MAC、IP）后再分享。

echo "===== build ====="
getprop ro.product.model
getprop ro.product.device
getprop ro.build.version.release
getprop ro.build.version.sdk
getprop ro.build.display.id
getprop ro.build.tags

echo "===== cpu / mem ====="
cat /proc/cpuinfo | grep -E "Processor|Hardware|Revision" | head -5
free

echo "===== display ====="
wm size
wm density

echo "===== identity (会暴露唯一标识，分享前务必脱敏) ====="
getprop ro.serialno
getprop ro.boot.serialno

echo "===== usb / adb ====="
getprop sys.usb.config
getprop persist.sys.usb.config
getprop init.svc.adbd
settings get global adb_enabled

echo "===== selinux ====="
getenforce

echo "===== packages (third-party) ====="
pm list packages -3

echo "===== 关键命令是否可用 ====="
for c in cmd su setenforce dumpsys pm am settings; do
    if command -v "$c" >/dev/null 2>&1; then
        echo "$c: yes"
    else
        echo "$c: NO"
    fi
done
