#!/usr/bin/env bash
# 一键清屏：等价于手动按两次电源键。
# 原理：休眠触发 white mode + waveform:3，是这台机器上最彻底的全刷。
#
# 用法：./clear_screen.sh

set -e
ADB="${ADB:-adb}"

"$ADB" shell "input keyevent 26; sleep 2; input keyevent 224"
echo "done: sleep + wake"
