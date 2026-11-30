#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把实机截图裁切/遮盖成可公开版本。

默认策略（针对 Kindle SY69JL 的 600x800 截图）：
- 只保留顶部 N 像素（系统 tab 栏 + 应用标题行 + 悬浮按钮）；
- 把状态栏整条涂灰（那里有设备主人名、Wi-Fi、时间）；
- 内容区（书架、账号、书名）整体裁掉。

用法：
    python sanitize_screenshots.py 原始.png 输出.png --height 230 --status-bar 34
"""
import argparse
import os

from PIL import Image, ImageDraw


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("src")
    ap.add_argument("dst")
    ap.add_argument("--height", type=int, default=230, help="保留的顶部高度")
    ap.add_argument("--status-bar", type=int, default=34, help="状态栏高度（会被涂掉）")
    ap.add_argument("--fill", default="120,120,120")
    args = ap.parse_args()

    rgb = tuple(int(x) for x in args.fill.split(","))
    img = Image.open(args.src).convert("RGB")
    w, _h = img.size
    img = img.crop((0, 0, w, min(args.height, img.size[1])))

    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, w, args.status_bar], fill=rgb)
    # 底部再压一条白边，避免裁切边缘残留半行文字
    d.rectangle([0, img.size[1] - 6, w, img.size[1]], fill=(255, 255, 255))

    os.makedirs(os.path.dirname(os.path.abspath(args.dst)) or ".", exist_ok=True)
    img.save(args.dst)
    print("saved", args.dst, os.path.getsize(args.dst), "bytes")


if __name__ == "__main__":
    main()
