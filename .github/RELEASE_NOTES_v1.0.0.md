# Kindle SY69JL WeRead E-Ink Reader — Initial Public Release

> **历史文件，保留原样。** 本文件是 v1.0.0 发布时的原始说明。其中关于波形语义（把 `waveform:257` 称作 DU）、dexopt 根因、首次安装顺序的表述，已在 **v1.0.1** 中修正。请以 [RELEASE_NOTES_v1.0.1.md](RELEASE_NOTES_v1.0.1.md) 为准。

**v1.0.0 / launcher v1.9 (versionCode 10) / 2026-11-30**

把一个 Kindle SY69JL 咪咕版改造成开机直入微信读书的专用墨水屏阅读器，全程不刷机、不碰 Fuse、不改 U-Boot 环境。

---

## 适用范围

| 项目 | 要求 |
|---|---|
| 设备型号 | Kindle SY69JL（咪咕版），产品代号 `KFBJWI` / `eanab` |
| SoC | Freescale i.MX6SL |
| 系统 | Fire OS 5.7.2.8 / Android 5.1.1（API 22） |
| 必须的硬件条件 | 能拆机、能在 UART 焊盘上焊 3 根线 |
| 不适用 | 其他 Kindle 型号（Paperwhite / Oasis / KT4 等），启动链与桌面结构完全不同 |

---

## 已验证的结果

| 项目 | 结果 | 证据 |
|---|---|---|
| 开机自动进微信读书 | ✅ 多次冷启动 | `boot.log` + 窗口时间戳 |
| 微信读书可用 | ✅ 1.0.0，登录/书架/正文/翻页 | 实机操作 |
| 桌面入口 | ✅ 三按钮自制桌面 | 截图 |
| 悬浮「桌面」按钮 | ✅ 可拖动、位置持久化、长按复位 | `drag end x=281 y=383` 等日志 |
| USB ADB 自恢复 | ✅ 4/4 冷启动，3.096 s | `boot.log` 五行链 |
| 从任意界面回桌面 | ✅ 五类场景 | dumpsys + 截图 |

---

## 已知限制（务必先读）

1. **微信读书锁在 1.0.0**。1.9.9+ 的 `minSdk` 是 23/24，本机 API 22 直接拒装；1.9.3/1.9.5 因 `INSTALL_FAILED_DEXOPT`（dex2oat 内存不足）失败。
2. **没有自动清屏**。系统没有"每 N 页全刷"机制，第三方应用也拿不到翻页事件。手动最快的方式是短按电源休眠再唤醒。
3. **无法替换默认桌面**。`pm set-home-activity` 与 `cmd` 在固件里不存在，`SET_PREFERRED_APPLICATIONS` 权限拿不到。
4. **顶部 90 px 系统 tab 栏无法隐藏**，点 KINDLE 会跳到原生图书馆。
5. **开机黑屏约 68 秒**是固件行为（`BOOT TIMEOUT: forcing display enabled`），不是故障。
6. **断电后必须按住电源约 10 秒**才能开机，短按无效。
7. **拆掉 UART 后不要再装新 APK**——装坏了既没 ADB 也没串口。

完整列表见 `docs/17-known-limitations.md`。

---

## 使用方法

```
按住电源 10 秒 → 等约 100 秒 → 自动进入微信读书书架
```

| 想做什么 | 怎么做 |
|---|---|
| 回桌面 | 微信读书里连按两次返回；或点右上角悬浮「桌面」 |
| 进阅读 | 桌面第一个按钮 |
| 微信读书卡住 | 桌面 →「重启微信读书」 |
| 换位置 | 拖动悬浮按钮；长按 1.2 秒复位 |
| 清残影 | 短按电源休眠，再短按唤醒 |
| 维护 | 插 USB，等 100 秒，`adb devices` 应能看到设备 |

---

## 安装与回滚

**安装**（需要先有 UART 或 ADB 通道）：

```bash
# 1) 装微信读书 1.0.0（流式，不落地）
adb shell sh install_apk_streaming.sh http://<PC_IP>:8000/weread-1.0.0.apk 27479161

# 2) 装启动器
adb install -r weread-starter.apk

# 3) 授权（缺一不可）
adb shell pm grant com.kindleboot.launcher android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.kindleboot.launcher SYSTEM_ALERT_WINDOW allow

# 4) 拉起桌面
adb shell am start -n com.kindleboot.launcher/.HomeActivity
```

**回滚**：

```bash
adb uninstall com.kindleboot.launcher
adb uninstall com.tencent.weread.eink
```

本项目没有修改任何系统分区，卸载即回到出厂状态。

---

## 本 Release 包含

- 源码：`launcher/source/`（6 个 Java 文件）
- 脚本：`scripts/`（主机侧 / 设备侧 / 诊断 / 安装 / 维护）
- 文档：`docs/00` ~ `docs/17`
- 脱敏日志与截图：`examples/`
- 许可证：MIT（代码）+ CC BY 4.0（文档）

**不包含**：Kindle 固件、Amazon 二进制、微信读书 APK、任何受版权保护的内容。

---

## 代码版本

| 组件 | 版本 |
|---|---|
| 项目 | v1.0.0 |
| 启动器 | v1.9 / versionCode 10 |
| 构建产物大小 | 29,075 B |
| 签名 | 自签名（使用者需自备 keystore） |

变更记录见 [CHANGELOG.md](https://github.com/folio-dev-io/kindle-sy69jl-weread/blob/main/CHANGELOG.md)。

---

## 致谢

感谢公开分享 Kindle 咪咕版资料的各位作者。本项目的所有源码为自行编写，调研阶段参考的仓库与许可证情况见 [third-party/REFERENCES.md](https://github.com/folio-dev-io/kindle-sy69jl-weread/blob/main/third-party/REFERENCES.md)。

---

## 免责声明

改造需要拆机、焊接与执行 shell 命令，可能导致保修失效、设备变砖、数据丢失。本项目按"现状"提供，不提供任何担保。**风险自负。**

本项目与 Amazon、腾讯无任何隶属或授权关系。
