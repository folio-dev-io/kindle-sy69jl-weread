# 社区分享草稿

> 用途：仓库公开发布后，按渠道投放。**每个渠道先读规则再发，不要批量复制粘贴。**
> 发布前请把 `<owner>` 替换为实际 GitHub 用户名。

---

## 1. MobileRead（英文，技术向）

**版块**：`E-Book Readers` → `Kindle` 或 `Alternative Readers`（先看当期置顶规则）
**标题**：`Kindle SY69JL (Migu, i.MX6SL) turned into a WeRead e-ink reader — no flashing, fully reversible`

**正文**：

```
I picked up a Kindle SY69JL "Migu" edition (the China-market Kindle 8 variant,
KFBJWI / eanab, i.MX6SL @ 792 MHz, Fire OS 5.7.2.8 / Android 5.1.1) and turned
it into a single-purpose WeRead reader.

The interesting part is what I did NOT do: no custom ROM, no bootloader unlock,
no fuse writes, no U-Boot env changes. HAB secure boot is enabled on this
device, so a bad flash is unrecoverable from UART alone. Everything here lives
in user space.

What worked:
- UART shell access (115200 8N1 on ttymxc0) as the only entry point
- Installing WeRead via "pm install-write from stdin" — no file ever lands on
  the device, which sidesteps the SELinux write restrictions entirely
- A ~500 line launcher: BOOT_COMPLETED -> custom home screen -> WeRead,
  plus a draggable overlay "home" button
- USB ADB self-recovery. Amazon's init.fosflags.sh strips ADB on every boot
  (ro.build.tags=release-keys), so the launcher re-writes adb_enabled after
  BOOT_COMPLETED. 4/4 cold boots, ~3.1 s.

Measured E-Ink behaviour (maybe useful to others):
- Page turns are pure waveform:257 / updatemode:0 (DU). Six consecutive turns
  produced zero full refreshes. There is no "full refresh every N pages".
- Full refresh (waveform:2, GC16) only happens on Activity transitions.
- Boot shows a black screen for 68-69 s: WindowManager "BOOT TIMEOUT: forcing
  display enabled". Consistent across five boots.
- A cold power-on needs the power button held ~10 s; a short press does nothing.

Known limits, stated plainly: WeRead is pinned to 1.0.0 (1.9.x fails with
INSTALL_FAILED_DEXOPT on 498 MB RAM; 1.9.9+ needs minSdk 23), there is no
automatic ghosting cleanup, and the default launcher cannot be replaced.

Docs + source: https://github.com/<owner>/kindle-sy69jl-weread

Happy to answer questions about the UART pinout or the ADB bootstrap.
```

---

## 2. XDA Developers（英文，偏改造）

**版块**：`Kindle` 或 `Android General`（按当期分类）
**标题**：`[Guide] Kindle SY69JL (Migu) as a WeRead reader — UART + ADB bootstrap, no flashing`

**正文**：用上面 MobileRead 版本，但开头加一段：

```
Note: this is NOT a ROM. There is nothing to flash. If you are looking for a
custom Android build for this device, this is not it — HAB secure boot makes
that impractical without a signed image.
```

结尾加：

```
If you only care about "how do I get a shell on this thing", jump to
docs/03-uart-connection.md. The four gotchas there (TX/RX crossing, \r\n vs \r,
120-char line limit, wget -q) will save you an hour.
```

---

## 3. Reddit r/kindle（英文，轻量）

**标题**：`Turned a Kindle Migu (SY69JL) into a WeRead-only reader without flashing it`

**正文**（保持短，附链接）：

```
Device: Kindle SY69JL Migu (KFBJWI/eanab), i.MX6SL, Fire OS 5.7.2.8.

Instead of flashing anything (HAB secure boot is on, so bricks are permanent),
I got a shell over UART, installed WeRead through `pm install-write` from stdin,
and wrote a small launcher so it boots straight into the app.

It also re-enables USB ADB on every boot, because Amazon's boot script strips it.

Full write-up with the measured E-Ink waveform data (DU 257 vs GC16, ghosting,
68 s boot timeout): https://github.com/<owner>/kindle-sy69jl-weread

Caveat: WeRead is stuck at 1.0.0 on this hardware, and you have to solder to
UART to start. Not a beginner project.
```

---

## 4. 中文社区（CSDN / 酷安 / 知乎 / B 站简介）

**标题**：`把 Kindle 咪咕版改成微信读书专用机：不刷机、可回滚的完整方案`

**正文**：

```
设备：Kindle SY69JL 咪咕版（KFBJWI / eanab，i.MX6SL 792MHz 单核，Fire OS
5.7.2.8 / Android 5.1.1，498MB 内存，600×800 墨水屏）。

目标：开机直接进微信读书，能触摸翻页，长期能维护，出问题能退回原样。

关键取舍：这台机器是 HAB 安全启动 + Bootloader 锁定，刷坏就是真砖，UART
只能看不能救。所以全程不刷机、不碰 Fuse、不改 U-Boot 环境，只做用户空间
的三件事：
1. UART 拿 shell（唯一入口）
2. pm 的 stdin 流式安装（APK 不落地，绕开 SELinux 写限制）
3. 一个 500 行的启动器（开机拉起微信读书 + 恢复 USB ADB + 悬浮回桌面按钮）

几个反直觉的实测结论：
- 微信读书 1.9.x 装不上，不是签名问题，是 dex2oat 内存不够（装的时候只剩
  13MB 空闲）；1.9.9+ 是 minSdk 23 硬门槛。最后只能用 1.0.0。
- ADB 每次开机都会消失，因为 Amazon 的 init.fosflags.sh 看到
  ro.build.tags=release-keys 就把它关掉。必须在 BOOT_COMPLETED 之后重新写
  adb_enabled 并触发变更通知，只改值不发通知没用。
- 开机黑屏 68 秒是固件行为（WindowManager BOOT TIMEOUT），五次开机完全一致，
  不是我们改出来的。
- 翻页 100% 是局部刷新（waveform 257），系统没有"每 N 页自动全刷"，残影只能
  手动清，最快的方式是短按电源休眠再唤醒。
- 断电后必须按住电源约 10 秒才能开机，短按没用。

完整文档 18 篇 + 源码 + 脱敏日志：https://github.com/<owner>/kindle-sy69jl-weread

有同型号设备想复现的，先看 docs/15（项目历史，含四个被推翻的结论），能少走
很多弯路。
```

---

## 5. B 站视频脚本（3–5 分钟）

> 需要真实素材。**没有素材就不要做**，不要伪造过程。

| 时间 | 画面 | 旁白要点 |
|---|---|---|
| 0:00–0:30 | 改造前的咪咕版，开机进原生书架 | 这台机器出厂只能看 Kindle 和咪咕，第三方应用装了也没入口 |
| 0:30–1:10 | 拆机、UART 三点、串口输出 u-boot | 唯一入口是串口；讲三个坑（交叉、\r\n、wget -q） |
| 1:10–1:50 | 流式安装过程（屏幕滚动 pm 输出） | APK 不落地，绕开 SELinux |
| 1:50–2:40 | 冷启动：按住 10 秒 → 黑屏 → 桌面 → 微信读书 | 黑屏 68 秒是固件行为 |
| 2:40–3:20 | 翻页、悬浮按钮拖动、连按两次返回 | 演示五类入口场景 |
| 3:20–4:00 | 残影前后对比：翻 10 页 vs 休眠唤醒后 | DU 累积 vs white mode 全刷 |
| 4:00–4:30 | USB 插上，adb devices 出现 | ADB 自恢复 |
| 4:30–5:00 | 仓库页面 | 不刷机、可回滚、局限说清楚 |

**禁止出现**：微信账号、个人书架、设备序列号、密码、IP。

---

## 6. 发布节奏建议

| 顺序 | 渠道 | 间隔 |
|---|---|---|
| 1 | GitHub 自身（Topics + Release） | 发布当天 |
| 2 | MobileRead | 第 1 天 |
| 3 | Reddit r/kindle | 第 2 天 |
| 4 | XDA | 第 3 天 |
| 5 | 中文社区（CSDN/知乎/酷安） | 第 4 天 |
| 6 | B 站视频 | 有素材再说 |

不要同一天全渠道铺开——先看前两个渠道的反馈，把 FAQ 补进去，再往后面投。
