# 14 · 回滚、自救与"什么才算砖"

## 1. 回滚到原厂状态

本项目没有改任何系统分区，所以"回滚"只是**卸载两个应用 + 恢复两个设置**：

> **前提**：下面命令走 USB ADB，也就是要求启动器已装好并成功恢复了 ADB。如果你刚装完启动器、ADB 还没起来，把命令去掉 `adb` / `adb shell` 前缀，改用 UART console 执行（见 [03](03-uart-connection.md)）。

```bash
# 1) 卸载启动器（会丢失 uid 10003 与已授予的权限）
adb uninstall com.kindleboot.launcher

# 2) 卸载微信读书
adb uninstall com.tencent.weread.eink

# 3) 恢复 ADB 关闭状态（可选）
adb shell settings put global adb_enabled 0

# 4) 清理残留
adb shell rm -rf /sdcard/Android/data/com.kindleboot.launcher
adb shell rm -f /sdcard/Download/tmp/*.tmp
```

执行完后设备回到"出厂系统 + 没有任何第三方应用"的状态，原生 Kindle 书架正常工作。

> **注意**：卸载启动器会丢掉 `WRITE_SECURE_SETTINGS` 的授权（`pm grant` 是按 uid 记录的）。重装后必须重新授权一次。

## 2. 重装（保留 ADB 时最常用）

```bash
adb install -r weread-starter.apk
adb shell pm grant com.kindleboot.launcher android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.kindleboot.launcher SYSTEM_ALERT_WINDOW allow
adb shell am start -n com.kindleboot.launcher/.HomeActivity
```

**第二条不能漏。** 漏了之后的症状是：开机正常、桌面正常，但 ADB 再也不自动恢复（`boot.log` 里会是 `success=false`）。

## 3. 自救流程（按顺序试，别急着拆机）

### 3.1 单个界面卡住

1. 等 30 秒。单核 792 MHz，微信读书冷启动本来就要 7–10 秒，偶发卡顿会自己好。
2. **连按两次返回键** → 回桌面。
3. 点右上角悬浮「桌面」按钮 → 桌面 →「重启微信读书」。
4. 短按电源休眠，等 5 秒，再短按唤醒。

### 3.2 整机无响应

1. 长按电源关机（看到屏幕有反应就松手，别按满 20 秒）。
2. 按住电源约 10 秒开机。
3. 等 100 秒。

### 3.3 开机后进不去微信读书，但能看到桌面

1. 桌面 →「重启微信读书」。
2. 还不行 → 桌面 →「Kindle 图书馆」，确认系统本身正常。
3. 系统正常但微信读书一直起不来 → 接 USB 看 `boot.log` 与 `logcat`。

### 3.4 完全黑屏、按电源无反应

先确认是不是"没电"：插上充电器等 10 分钟，再按住电源 10 秒。

## 4. 什么才算"真砖"

**同时**满足三条才算：

| # | 条件 | 怎么验证 |
|---|---|---|
| 1 | 按住电源 10 秒，屏幕毫无变化 | 目视 |
| 2 | 电脑完全看不到设备 | 设备管理器无 `VID_1949`；Linux `lsusb` 无 1949 |
| 3 | 等 3 分钟仍无反应 | 计时 |

只有这时才值得拆机把 UART 焊回去。

> **UART 能做什么、不能做什么（v1.0.1 明确边界）**
>
> - **能**：看到 u-boot 与 kernel 的完整启动日志，判断卡在哪一步；
> - **能**：系统正常启动后，提供一个 UID 0、但 SELinux 域为 `shell` 的 Android console（受限 root，见 [05 · 1.1](05-android-environment.md)）；
> - **不能保证**：进入 U-Boot 命令行。本机 autoboot 已开启，可中断窗口极短；且 bootloader 处于锁定状态，即使进入也无法用它执行刷写；
> - **不能**：修复分区损坏。HAB 校验失败后，UART 只能告诉你"校验失败"，没有任何写入通道。
>
> 所以准确的说法是：**UART 是诊断通道，不是救援通道。** 它能回答"死在哪里"，不能回答"怎么修好"。

**下面这些都不算砖**：

- 微信读书闪退 → 应用问题
- 触摸失灵 → 可能排线，重开前框检查
- 屏幕全黑但插 USB 有 0251 → 系统在跑，只是没显示，接 ADB 处理
- 桌面起不来但微信读书能进 → 启动器的 Activity 问题

## 5. 关键：签名密钥

APK 用自签名证书。**这个 keystore 丢了会怎样：**

| 场景 | 后果 |
|---|---|
| 有 keystore | `adb install -r` 覆盖安装，uid 不变，权限保留 |
| 没有 keystore | 新包签名不同 → `INSTALL_FAILED_UPDATE_INCOMPATIBLE` → 必须先卸载，uid 变化，**所有 `pm grant` 要重做** |

所以备份里必须包含：

- `kindleboot.p12`（keystore）
- 密码（单独记录，**不要和 keystore 放在同一个仓库里**）
- `weread-starter.apk`（已签名的成品）

## 6. 串口拆除的四个前置条件

拆掉 UART 飞线之后就失去了最终的诊断通道，必须全部满足才能拆：

- [ ] 启动器连续 ≥3 次冷启动通过
- [ ] USB ADB 自恢复连续 ≥3 次通过
- [ ] 有可用的 APK + keystore 备份
- [ ] 有书面的自救卡（不依赖记忆）

本项目在 v1.9 冷启动验收通过、备份完成后拆除。

## 7. 拆掉串口后的铁律

> **不要再往这台机器上装新版本的 APK。**

原因：ADB 自恢复依赖启动器在 `BOOT_COMPLETED` 执行。如果装进去一个坏包，启动器起不来 → ADB 不会来 → 没有串口 → 没有任何入口 → 只能拆机重焊。

要更新，先焊回串口，验证新版本通过后再拆。

## 8. 最坏情况的成本

| 情况 | 恢复方式 | 成本 |
|---|---|---|
| App 崩溃/卡死 | 返回键 / 悬浮按钮 / 重启微信读书 | 秒级 |
| App 装坏，但 Android 仍能启动（UART console 可用） | 串口 `pm uninstall` + 重装 | 10 分钟 |
| App 装坏（无串口，ADB 也来不了） | 拆前框、焊回 UART | 1–2 小时 + 拆机风险 |
| 系统分区被改坏 | **无法恢复**（HAB 校验失败） | 设备报废 |

最后一行就是本项目坚持"不刷机、不碰 Fuse、不改 U-Boot 环境"的全部理由。
