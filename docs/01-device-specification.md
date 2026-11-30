# 01 · 设备规格（实测）

数据来源分三类，逐项标注：**A** = 设备自身打印/属性；**B** = 通过行为推断；**C** = 未验证。

## 1. 基本信息

| 项目 | 值 | 来源 |
|---|---|---|
| 商品名 | Kindle 咪咕版（第八代 Kindle 硬件） | A（外包装/型号） |
| 型号 | `SY69JL` | A |
| 产品代号 | `KFBJWI` | A（`ro.product.model`） |
| 平台代号 | `eanab` | A（`ro.product.device`、U-Boot） |
| 序列号 | 已在所有公开材料中替换为 `[REDACTED_DEVICE_SERIAL]` | — |
| 出厂系统 | Fire OS 5.7.2.8 | A（`ro.build.display.id` = `2.1.0-ga-rc3`） |
| Android 版本 | 5.1.1 / API 22 | A |
| 构建标签 | `release-keys` | A（`ro.build.tags`） |

## 2. 硬件

| 项目 | 值 | 来源 |
|---|---|---|
| SoC | Freescale i.MX6SL rev1.3 | A（U-Boot：`CPU: Freescale i.MX6SL rev1.3 at 792 MHz`） |
| CPU | Cortex-A9 **单核** @ 792 MHz | A |
| GPU | 无 3D GPU（i.MX6SL 只有 2D 加速单元） | A（`ro.board.platform` 与渲染表现一致） |
| 内存 | 512 MiB 物理；Android 可见 `MemTotal ≈ 509,944 KB` | A |
| 存储 | eMMC，`mmc1` 为系统盘 | A（U-Boot `mmc1(part 0) is current device`） |
| 屏幕 | 600×800 电子墨水屏 | A（`wm size`、截图尺寸） |
| 触摸 | 电容触摸，支持单点 | A |
| 无线 | Broadcom bcmdhd，固件 `7.45.97.13` | A（内核日志） |
| 电源管理 | ROHM **BD7181x** PMIC（含 RTC、充电） | A（`/sys/class/power_supply/bd7181x_*`） |
| 电池 | 满电 4.2 V 左右，`capacity=100` | A |
| USB | `VID_1949`，`PID_0251`（MTP）/ `PID_0252`（MTP+ADB） | A（Windows 设备管理器） |
| 按键 | **仅一个电源键**，无返回/Home/音量键 | A |

## 3. 启动链

```
BootROM (HAB) → SPL → U-Boot 2014.04 → Linux 3.10.53-lab126 → Android
```

U-Boot 启动横幅（脱敏自实机）：

```
U-Boot 2014.04-g4149b2b (Nov 21 2017 - 19:04:04)
CPU:   Freescale i.MX6SL rev1.3 at 792 MHz
CPU:   Temperature 37 C
Reset cause: unknown reset
DRAM:  512 MiB
Secure boot enabled
HAB Configuration: 0xcc, HAB State: 0x99
No HAB Events Found!
HAB success!
Passed HAB authentication!
```

关键结论（A 级）：

- **HAB 安全启动是开着的**，且每次启动都会校验内核与 ramdisk 签名（`Image AUTHENTICATED with PRODUCTION certificate`）。
- 因此**任何对 boot/recovery 分区的写入都会导致无法启动**，且没有恢复手段。这是本项目坚持"不刷机"的根本原因。

内核命令行（实机）：

```
console=ttymxc0,115200 init=/init androidboot.console=ttymxc0 consoleblank=0
androidboot.hardware=freescale androidboot.selinux=enforcing
uart_at_4M androidboot.serialno=[REDACTED_DEVICE_SERIAL]
androidboot.unlocked_kernel=false androidboot.prod=1
```

注意两点：

- `androidboot.selinux=enforcing`：SELinux 强制模式，没有 permissive。
- `unlocked_kernel=false`：内核锁定，禁止加载未签名模块。

## 4. 软件环境

| 项目 | 值 |
|---|---|
| ADB shell 用户 | `uid=2000(shell)`，`context=u:r:shell:s0` |
| UART console 用户 | `uid=0(root)`，但 SELinux 域同样是 `u:r:shell:s0`（受限 root，见 [05 · 1.1](05-android-environment.md)） |
| root | **没有不受限制的 root**。无 `su`，无 Magisk，`adb root` 不支持；UART 的 UID 0 受 shell 域约束，不能 remount `/system` |
| SELinux | `Enforcing`，`untrusted_app` 域限制严格 |
| 可用命令 | toybox/busybox 常规集合，`pm`、`am`、`settings`、`dumpsys`、`input` 可用 |
| 缺失命令 | `cmd`（不存在）、`pm set-home-activity`（不存在） |
| 日志缓冲 | `ro.logd.size = 64K`，非常小，开机日志极易被冲掉 |

### 为什么 `ro.logd.size=64K` 很重要

微信读书冷启动瞬间会产生大量日志，把 `BOOT_COMPLETED` 前后的记录整段冲掉。本项目为此在启动器里加了落盘日志（`BootLog`），把关键节点同时写到

```
/sdcard/Android/data/com.kindleboot.launcher/files/boot.log
```

该路径属于应用私有外部目录，**不需要任何运行时权限**，可直接 `adb pull`。这是后续所有开机验证能够复核的前提。

## 5. 与"标准 Kindle"的差异

很多人会拿 Paperwhite 的经验套这台机器，会踩坑：

| 差异点 | 标准 Kindle | SY69JL 咪咕版 |
|---|---|---|
| 系统 | Linux + Java 框架 | Android 5.1.1 |
| 越狱 | 有成熟越狱链 | 无，HAB 锁定 |
| 启动器 | 可替换 | 系统桌面在 `systemui` 内，第三方改不了 |
| ADB | 可持久开启 | 每次开机被 Amazon 脚本清除 |
| 按键 | 有 Home/返回 | **只有电源键** |

理解这张表，就理解了本项目 80% 的难度来源。
