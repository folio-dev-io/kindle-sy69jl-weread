# -*- coding: utf-8 -*-
"""从原始日志中抽取可公开的片段，并做脱敏。

- 设备序列号 → [REDACTED_DEVICE_SERIAL]
- MAC 地址 → [REDACTED_MAC]
- 私有 IPv4 → [REDACTED_IP]
- Windows 用户目录 → [REDACTED_PATH]
"""
import os
import re

SRC_UART = r"D:\kindle\work_phase14\uart_boot.log"
SRC_BOOT = r"D:\kindle\backup_20261128\device\boot.log"
OUT = r"D:\kindle\repo\kindle-sy69jl-weread\examples\redacted-logs"

SERIAL = re.compile(r"G00[A-Z0-9]{12,}")
MAC = re.compile(r"\b([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}\b")
IPV4 = re.compile(r"\b(?:10|127|172\.(?:1[6-9]|2\d|3[01])|192\.168)(?:\.\d{1,3}){1,3}\b")
WINPATH = re.compile(r"[A-Za-z]:\\Users\\[^\\\s]+")


def clean(text):
    text = SERIAL.sub("[REDACTED_DEVICE_SERIAL]", text)
    text = MAC.sub("[REDACTED_MAC]", text)
    text = IPV4.sub("[REDACTED_IP]", text)
    text = WINPATH.sub("[REDACTED_PATH]", text)
    return text


def main():
    os.makedirs(OUT, exist_ok=True)

    # 1) u-boot 片段：从 Secure boot 到内核命令行
    raw = open(SRC_UART, "r", errors="ignore").read()
    lines = raw.splitlines()
    start = next((i for i, l in enumerate(lines) if "Secure boot enabled" in l), 0)
    end = next((i for i, l in enumerate(lines) if "Booting Linux" in l), min(len(lines), start + 60))
    excerpt = "\n".join(lines[start:end + 1])
    header = (
        "# U-Boot 启动片段（脱敏）\n"
        "# 来源：SY69JL 实机 UART 抓取，115200 8N1\n"
        "# 已替换：设备序列号 / MAC / IP / 本机路径\n"
        "#\n"
    )
    open(os.path.join(OUT, "uart_boot_excerpt.log"), "w", encoding="utf-8").write(
        header + clean(excerpt) + "\n")

    # 2) 启动器落盘日志（本身不含敏感信息，仍过一遍）
    boot = open(SRC_BOOT, "r", errors="ignore").read()
    header2 = (
        "# 启动器开机日志（v1.9，完整未删节）\n"
        "# 路径：/sdcard/Android/data/com.kindleboot.launcher/files/boot.log\n"
        "# 说明：START 显示 adb_enabled 初值为 0，END 显示 3.096 s 后 adbd 起来\n"
        "#\n"
    )
    open(os.path.join(OUT, "launcher-boot.log"), "w", encoding="utf-8").write(
        header2 + clean(boot))

    for n in sorted(os.listdir(OUT)):
        print(n, os.path.getsize(os.path.join(OUT, n)))


if __name__ == "__main__":
    main()
