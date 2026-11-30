#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""公开前隐私/密钥扫描。

扫描当前目录下所有被 git 跟踪（或将要跟踪）的文本文件，命中以下模式即报警：

  - 设备序列号（G00...）
  - MAC 地址
  - 私有 IPv4（10./172.16-31./192.168./127.）
  - Windows 用户目录路径
  - 邮箱地址
  - GitHub / AWS / Slack 等常见 token 前缀
  - PEM / OpenSSH 私钥头
  - 高风险二进制后缀（.apk/.img/.bin/.p12/.keystore/.so）

用法：
    python privacy_scan.py [目录] [--allow-email]
返回码 1 表示有命中。
"""
import os
import re
import sys

SKIP_DIRS = {".git", "__pycache__", "node_modules", "build", "dist", ".idea", ".vscode"}

BINARY_EXT = {".apk", ".img", ".bin", ".p12", ".pfx", ".jks", ".keystore",
              ".so", ".elf", ".dex", ".zip", ".png", ".jpg", ".webp"}

PATTERNS = [
    ("DEVICE_SERIAL", re.compile(r"\bG00[A-Z0-9]{12,}\b")),
    ("MAC", re.compile(r"\b(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\b")),
    ("PRIVATE_IP", re.compile(r"\b(?:10\.\d{1,3}|127\.\d{1,3}|192\.168\.\d{1,3}|172\.(?:1[6-9]|2\d|3[01])\.\d{1,3})\.\d{1,3}\b")),
    ("WIN_USER_PATH", re.compile(r"[A-Za-z]:\\Users\\[^\\\s\"']+")),
    ("EMAIL", re.compile(r"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b")),
    ("TOKEN", re.compile(r"\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16}|xox[baprs]-[A-Za-z0-9-]{10,}")),
    ("PRIVATE_KEY", re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH |PGP )?PRIVATE KEY-----")),
    ("ADB_KEY", re.compile(r"\badbkey\b")),
]

# 允许出现的白名单（文档里刻意保留的示例/保留地址）
ALLOW = [
    "192.0.2.",      # RFC 5737 文档保留地址
    "203.0.113.",
    "198.51.100.",
    "00:11:22:33:44:55",   # 占位示例
]


def is_allowed(line, hit_text):
    for a in ALLOW:
        if hit_text.startswith(a):
            return True
    return False


def scan(root, allow_email=False):
    findings = []
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for fn in filenames:
            path = os.path.join(dirpath, fn)
            rel = os.path.relpath(path, root).replace("\\", "/")
            ext = os.path.splitext(fn)[1].lower()

            if ext in BINARY_EXT and not rel.startswith("examples/sanitized-screenshots/"):
                findings.append((rel, 1, "BINARY_IN_REPO", "二进制文件不应入库：%s" % ext))
                continue

            try:
                with open(path, "r", encoding="utf-8", errors="strict") as f:
                    for lineno, line in enumerate(f, 1):
                        if len(line) > 4000:
                            line = line[:4000]
                        for name, rx in PATTERNS:
                            for m in rx.finditer(line):
                                text = m.group(0)
                                if name == "EMAIL" and allow_email:
                                    continue
                                if name == "EMAIL" and text.lower().endswith("@users.noreply.github.com"):
                                    continue   # GitHub 官方匿名提交地址，设计上即公开
                                if name == "ADB_KEY" and (rel == ".gitignore" or fn == "privacy_scan.py"):
                                    continue   # 忽略规则/扫描器自身会包含该关键字
                                if name in ("PRIVATE_IP", "MAC") and is_allowed(line, text):
                                    continue
                                findings.append((rel, lineno, name, text[:80]))
            except (UnicodeDecodeError, IsADirectoryError):
                continue
            except OSError:
                continue
    return findings


def main():
    root = sys.argv[1] if len(sys.argv) > 1 and not sys.argv[1].startswith("-") else "."
    allow_email = "--allow-email" in sys.argv

    findings = scan(root, allow_email)
    if not findings:
        print("OK: 未发现敏感信息")
        return 0

    print("发现 %d 处需要处理：" % len(findings))
    for rel, lineno, name, text in findings:
        print("  %-40s :%-5d [%s] %s" % (rel, lineno, name, text))
    return 1


if __name__ == "__main__":
    sys.exit(main())
