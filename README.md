# Kindle SY69JL 咪咕版改造：微信读书专用墨水屏阅读器

把一台 2017 年的 **Kindle SY69JL 咪咕版**（`KFBJWI` / `eanab`，i.MX6SL，Fire OS 5.7.2.8 / Android 5.1.1）改造成**开机直接进入微信读书、可触摸翻页、长期可维护**的专用电子墨水屏阅读器。

本项目**不刷机、不换系统、不碰 U-Boot 环境、不动 Fuse**，完整保留 Amazon 原厂 Fire OS 与 E-Ink 显示栈，只做三件事：

1. 通过 UART 拿到一个 Android console（uid 0，但 SELinux 域为 `shell`，是受限 root）；
2. 用 `pm` 的 stdin 流式安装把微信读书装进去；
3. 写一个极轻量的启动器，让它开机自动进微信读书，并顺带恢复 USB ADB。

> 所有结论都来自实机实测。文中标注 **A 级** = 有日志/命令回显/规格书直接支撑；**B 级** = 能解释现象但未做排他验证的推断。请勿把 B 级当既定事实。

![系统 tab 栏与悬浮入口](examples/sanitized-screenshots/01-system-tabs-and-entry-button.png)

---

## 一、最终结果

| 项目 | 结果 | 证据等级 |
|---|---|---|
| 设备 | Kindle SY69JL 咪咕版（`KFBJWI` / `eanab`） | A |
| SoC | Freescale i.MX6SL rev1.3，Cortex-A9 **单核 792 MHz**，无 3D GPU | A（U-Boot 启动打印） |
| 内存 | 512 MiB 物理，Android 可见约 498 MB | A |
| 屏幕 | 600×800 电子墨水屏，电容触摸 | A |
| 系统 | Fire OS 5.7.2.8 / Android 5.1.1（API 22）/ armeabi-v7a | A |
| 引导 | HAB 安全启动（`Secure boot enabled`），Bootloader 锁定 | A |
| 命令通道 | UART `ttymxc0` @115200 + 自建 TCP 双通道 | A |
| 微信读书 | **1.0.0 安装成功**（27,479,161 B，耗时 116.76 s），登录、书架、正文、翻页均可用 | A |
| 更高版本 | 1.9.9+ 因 `minSdk 23` 被拒（A）；1.9.3 / 1.9.5 报 `INSTALL_FAILED_DEXOPT`（A），原因判断为 dex2oat 内存不足（B） | A / B |
| 开机自启动 | **已完成**：BOOT_COMPLETED → 桌面 → 自动拉起微信读书，多次冷启动验证通过 | A |
| 微信读书入口 | **已完成**：自建桌面 + 常驻悬浮「桌面」按钮（可拖动） | A |
| USB ADB | **已完成**：开机自动恢复，4 次冷启动全部成功，自举耗时约 3.1 s | A |
| 刷新模式 | 局刷：日志 `waveform:257 / updatemode:0`，实测 **100–250 ms**；全刷：`waveform:2 / updatemode:1`，实测 **500–700 ms**。注意：日志值是 AndE 的**请求参数**，EPDC 实际选用的波形未观测（见 [11](docs/11-ande-waveform.md)） | 数值 A / 波形语义 B |
| 残影治理 | **部分完成**：实测系统无"每 N 页自动全刷"机制；提供 3 种手动清屏手段。**自动周期清屏未实现** | A |
| 断电开机 | 必须**按住电源约 10 秒**；从按下到可用约 100–110 秒 | A |
| 当前局限 | 微信读书版本被锁在 1.0.0；无法改默认桌面；无法应用层触发 TCP ADB 自启 | A |

---

## 二、改造后是什么体验

![自制桌面](examples/sanitized-screenshots/02-launcher-home.png)

- **开机**：按住电源 10 秒 → 约 100 秒后直接进微信读书书架，中间不需要任何操作。
- **退出**：微信读书里**连按两次返回**，落到自制桌面；或在任意界面点右上角悬浮「桌面」按钮。
- **桌面**：三个大按钮 —— 微信读书 / Kindle 图书馆 / 重启微信读书。
- **维护**：插上 USB 线，约 100 秒后 ADB 自动可用，不需要在设备上点任何东西。

---

## 三、它是怎么工作的

整条链路只有四个自研组件，全部在用户空间：

```
BOOT_COMPLETED
   │
   ├─► Boot (BroadcastReceiver)
   │      ├─► HomeActivity（自制桌面，带 auto_weread 标记）
   │      │      └─ 1.2 s 后 am start 微信读书
   │      └─► AdbBootstrap（独立线程）
   │             └─ ContentResolver.update(adb_enabled = 1)
   │                   └─ SettingsProvider notify → UsbDeviceManager
   │                         └─ sys.usb.config = mtp,adb → adbd 启动
   │
   └─► HomeActivity.onPause → FloatService（悬浮「桌面」按钮，TYPE_SYSTEM_ALERT）
```

关键点在于 **ADB 不是"打开开关"那么简单**：Amazon 的 `init.fosflags.sh` 每次开机都会因为 `ro.build.tags=release-keys` 把 ADB 关掉，所以必须在 `BOOT_COMPLETED` 之后重新制造一次 `adb_enabled` 的设置变更通知。细节见 [docs/06-adb-persistence.md](docs/06-adb-persistence.md)。

---

## 四、快速开始

> ⚠️ 前提：需要**拆机接 UART**。没有 UART 就没有第一条命令通道，后面全部无法开始。请先读 [docs/02-hardware-disassembly.md](docs/02-hardware-disassembly.md) 和 [docs/14-recovery-and-rollback.md](docs/14-recovery-and-rollback.md)。

整个部署分两个阶段，**不要跳阶段**：

### 阶段 A：首次部署（此时设备上还没有 ADB）

> **关键：第一次安装时没有 ADB 可用。** ADB 是启动器装好之后、由启动器自己在开机时打开的。所以下面五步全部走 **UART + TCP 双通道**，不要尝试 `adb install`。

1. **接串口**：拆后壳，找到 UART 三点（TX/RX/GND），用 USB-TTL 以 `115200 8N1` 连接。详见 [docs/03-uart-connection.md](docs/03-uart-connection.md)。
2. **建立命令通道**：用 `scripts/host/tcp_cmd_server.py` + 设备侧 `busybox nc` 组成双通道（命令下行 + 日志上行）。详见 [docs/04-uart-and-tcp-tools.md](docs/04-uart-and-tcp-tools.md)。
3. **流式安装微信读书**：`pm install-create` / `install-write` 从 stdin 读包，不落地文件，绕开 SELinux 写限制。脚本见 `scripts/install/install_apk_streaming.sh`。**必须用 1.0.0**，原因见 [docs/08-dexopt-troubleshooting.md](docs/08-dexopt-troubleshooting.md)。
4. **流式安装启动器，并授权**：用同一套流式安装装 `launcher/source` 构建出的 APK（构建脚本 `scripts/host/build_launcher_apk.py`，需要 JDK 17 + Android build-tools）。装完**在 UART console 上**执行两条授权命令（此时还没有 ADB）：
   ```sh
   pm grant com.kindleboot.launcher android.permission.WRITE_SECURE_SETTINGS
   appops set com.kindleboot.launcher SYSTEM_ALERT_WINDOW allow
   ```
   漏掉第一条 → 开机后 ADB 永远不会自恢复；漏掉第二条 → 悬浮窗 `addView()` 抛 `BadTokenException`。
5. **冷启动验证**：长按电源关机 → 按住 10 秒开机 → 等约 100 秒，确认桌面出现 → 微信读书自动拉起 → 悬浮按钮存在 → USB ADB 自动恢复。判据见 [docs/13-usb-maintenance.md](docs/13-usb-maintenance.md)。

### 阶段 B：日常维护（ADB 已可用）

阶段 A 的第 5 步成功之后，插上 USB、等约 100 秒，`adb devices` 就能看到设备，此后所有维护操作走 USB：

```bash
adb devices
adb install -r weread-starter.apk          # 覆盖安装（需要同一 keystore）
adb uninstall com.kindleboot.launcher      # 卸载
adb shell pm grant com.kindleboot.launcher android.permission.WRITE_SECURE_SETTINGS
adb shell "input keyevent 26; sleep 2; input keyevent 224"   # 一键清屏
```

回滚与自救见 [docs/14-recovery-and-rollback.md](docs/14-recovery-and-rollback.md)。

> 顺序总结：**UART → TCP → 装 App → 装启动器 → 授权 → 冷启动 → 才有 ADB → 之后才用 USB。**

---

## 五、这个项目**没有**做什么

明确列出来，避免误解：

- **没有刷机**：boot/system/recovery 分区一个字节都没动。
- **没有碰 Fuse**：没有 `fuse prog` / `fuse override` / 改 IDME / 改序列号。
- **没有改 U-Boot 环境**：没有 `saveenv`，没有改 `bootcmd` / `bootargs`。
- **没有不受限制的 root**：UART console 的 UID 是 **0**，但 SELinux 域是 `shell`；USB ADB 的 UID 是 **2000**。全程没有 `su`、没有 Magisk、没有 permissive、没有 `adb root`。详见 [docs/05 · 1](docs/05-android-environment.md)。
- **没有删 Amazon 系统应用**：没有停核心服务，没有清 dalvik-cache。
- **没有分发任何专有二进制**：仓库里不含 Kindle 固件、Amazon 库、微信读书 APK。

之所以这么克制：这台机器是 HAB 安全启动 + Bootloader 锁定，一旦刷坏就是真砖；UART 能看启动日志，但进不了 U-Boot 命令行、也无法修复分区。**用最小改动换最大可逆性**是本项目的第一原则。

---

## 六、目录结构

```
kindle-sy69jl-weread/
├── README.md / README_EN.md
├── docs/                     # 18 篇技术文档，按改造顺序排列
├── launcher/                 # 自研启动器源码（Java，无第三方依赖）
├── scripts/
│   ├── host/                 # 电脑侧：TCP 命令服务、日志接收、APK 构建
│   ├── device/               # 设备侧：流式安装、属性读取
│   ├── diagnostics/          # 开机耗时分析、截图脱敏
│   ├── install/              # 安装流程
│   └── maintenance/          # 日常维护（清屏、ADB 检查）
├── examples/
│   ├── redacted-logs/        # 脱敏后的真实日志片段
│   └── sanitized-screenshots/
└── third-party/REFERENCES.md # 参考过的第三方仓库与许可证
```

文档索引：

| 文档 | 内容 |
|---|---|
| [00-project-overview](docs/00-project-overview.md) | 项目目标、边界、总体路线 |
| [01-device-specification](docs/01-device-specification.md) | 硬件与系统规格实测 |
| [02-hardware-disassembly](docs/02-hardware-disassembly.md) | 拆机与 UART 焊盘定位 |
| [03-uart-connection](docs/03-uart-connection.md) | 串口接线、波特率、丢字符问题 |
| [04-uart-and-tcp-tools](docs/04-uart-and-tcp-tools.md) | 双通道命令执行机制 |
| [05-android-environment](docs/05-android-environment.md) | shell 域、SELinux、权限边界 |
| [06-adb-persistence](docs/06-adb-persistence.md) | ADB 为何每次开机消失，如何恢复 |
| [07-weread-installation](docs/07-weread-installation.md) | 版本筛选、安装、登录 |
| [08-dexopt-troubleshooting](docs/08-dexopt-troubleshooting.md) | `INSTALL_FAILED_DEXOPT` 故障复盘与原因判断 |
| [09-boot-launcher](docs/09-boot-launcher.md) | 启动器设计与入口问题 |
| [10-memory-optimization](docs/10-memory-optimization.md) | 内存实测与后台服务取舍 |
| [11-ande-waveform](docs/11-ande-waveform.md) | E-Ink 刷新链路与波形码 |
| [12-ghosting-optimization](docs/12-ghosting-optimization.md) | 残影根因与三种清屏实测 |
| [13-usb-maintenance](docs/13-usb-maintenance.md) | 日常维护与验收判据 |
| [14-recovery-and-rollback](docs/14-recovery-and-rollback.md) | 回滚、自救、什么情况才算砖 |
| [15-project-history](docs/15-project-history.md) | 十个阶段 + 走过的弯路 |
| [16-faq](docs/16-faq.md) | 常见问题 |
| [17-known-limitations](docs/17-known-limitations.md) | 明确做不到的事 |

---

## 七、重要警告

1. **UART 是唯一的诊断通道，不是修复通道**。它能看启动日志、能给 Android console，但进不了 U-Boot 命令行，也修不了分区损坏（见 [docs/14](docs/14-recovery-and-rollback.md)）。拆掉串口后，如果启动器装坏且 ADB 起不来，就只能重开前框重焊。
2. **不要安装更高版本的微信读书**。1.9.9+ 被 `minSdk` 硬拒；1.9.3 / 1.9.5 报 `INSTALL_FAILED_DEXOPT`（原因判断为内存不足，未证实）。反复尝试会拖慢系统。
3. **不要试图改默认桌面**。`pm set-home-activity` 与 `cmd` 在 Amazon 固件里不存在，`SET_PREFERRED_APPLICATIONS` 是 `signature|trustlevel1`，应用层拿不到。
4. **开机黑屏 68 秒是固件基线**，不是故障。`WindowManager: BOOT TIMEOUT: forcing display enabled`，五次开机实测 68–69 秒。
5. **断电后必须按住电源约 10 秒**，短按不会开机。

---

## 八、许可证

- 自编代码（`launcher/`、`scripts/`）：**MIT**，见 [LICENSE](LICENSE)
- 自编文档（`docs/`、README）：**CC BY 4.0**，见 [docs/LICENSE-CC-BY-4.0.txt](docs/LICENSE-CC-BY-4.0.txt)
- 第三方组件与参考项目：见 [third-party/REFERENCES.md](third-party/REFERENCES.md)

本项目与 Amazon、腾讯无关，未获其授权或背书。Kindle、Fire OS 是 Amazon 的商标；微信读书是腾讯的产品。仓库中不包含任何一方的专有二进制。
