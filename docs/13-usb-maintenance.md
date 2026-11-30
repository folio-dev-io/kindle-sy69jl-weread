# 13 · 日常维护：USB ADB 与验收判据

## 1. 一句话

插上 USB 线，等约 100 秒，ADB 自动可用。不需要在设备上点任何东西。

这句话背后是 [06](06-adb-persistence.md) 那一整套机制。本页讲**怎么用、怎么判断、怎么排查**。

## 2. 判据：怎么确认 ADB 真的可用

### 2.1 错误判据（曾经踩过）

**"设备管理器里看到 PID_0252 就是好了"——错的。**

开机早期会有一个**持续约 1.4 秒的假 0252**：`init` 先按上次遗留的 `persist.sys.usb.config` 把 gadget 配成 mtp,adb，随后 Amazon 的脚本把 adb 摘掉，退回 0251。

真实记录：

```
22:52:48.849  PID_0252    ← 假的，1.4 秒
22:52:50.259  PID_0251
22:54:20.982  PID_0252    ← 真的
```

### 2.2 正确判据（任选其一）

```bash
# A. PID 0252 持续 10 秒以上
# B. adb 能列出设备
adb devices
# 输出应包含 G000...  device（序列号已脱敏）

# C. adbd 真的在跑
adb shell getprop init.svc.adbd      # → running
```

三条里 **B 最可靠**，因为它直接验证了协议层可用，而不只是 USB 描述符。

## 3. 时间预期

| 阶段 | 时间 |
|---|---|
| 按住电源到屏幕点亮 | 约 68–70 s（固件 `BOOT TIMEOUT`） |
| 到 `BOOT_COMPLETED` | 内核启动后 85–100 s |
| 到桌面出现 | +0.5 s |
| 到微信读书可用 | +8–9 s |
| 到 ADB 可用 | +3 s（自举耗时） |

**从按下电源到 ADB 可用，总计约 100–110 秒。**

早期验收时曾因为"用户说重启了，我 30 秒后就去查"，误判为"ADB 没恢复"。教训：**验收窗口至少要等 90 秒。**

## 4. 常用维护命令

### 4.1 看开机日志（最有用的一个）

```bash
adb shell cat /sdcard/Android/data/com.kindleboot.launcher/files/boot.log
```

正常输出形如：

```
11-28 22:54:19.533 KindleAdbBootstrap boot: HomeActivity shown, weread will auto-launch
11-28 22:54:19.536 KindleAdbBootstrap BOOT_COMPLETED home=true -> adb bootstrap scheduled
11-28 22:54:19.541 KindleAdbBootstrap thread start
11-28 22:54:19.578 KindleAdbBootstrap START adb_enabled=0 adbd=stopped
11-28 22:54:22.655 KindleAdbBootstrap END after=1 adbd=running sys.usb=mtp,adb
                                     persist.usb=mtp,adb state=mtp,adb success=true cost=3096ms
```

这条日志是判断"开机链路是否正常"的第一现场，**比 logcat 可靠**（logcat 缓冲只有 64 K，很容易被冲掉）。

### 4.2 一键清屏

```bash
adb shell "input keyevent 26; sleep 2; input keyevent 224"
```

### 4.3 重启微信读书

```bash
adb shell am force-stop com.tencent.weread.eink
adb shell am start -n com.tencent.weread.eink/com.tencent.weread.LauncherActivity
```

### 4.4 手动拉起桌面

```bash
adb shell am start -n com.kindleboot.launcher/.HomeActivity
```

### 4.5 查 USB 配置

```bash
adb shell getprop sys.usb.config        # mtp,adb
adb shell getprop persist.sys.usb.config
adb shell getprop init.svc.adbd         # running
```

## 5. 无线维护（可选）

USB 线不方便时，可以先通过 USB 开一次 TCP ADB：

```bash
adb tcpip 5555
adb connect <device-ip>:5555
```

注意：

- **必须先有 USB 连接**才能执行 `adb tcpip`；
- 重启后失效（`service.adb.tcp.port` 是 `shell_prop`，应用层写不了，见 [06 · 5](06-adb-persistence.md)）；
- 局域网内无认证，用完建议 `adb usb` 切回。

## 6. 排查表

| 现象 | 可能原因 | 处理 |
|---|---|---|
| 等了 2 分钟 `adb devices` 为空 | 启动器没跑起来 | 看 `boot.log` 是否存在；不存在说明 App 没被拉起 |
| 有 0252 但 `adb devices` 空 | 假 0252 或 adbd 刚起 | 再等 10 秒；查 `init.svc.adbd` |
| `boot.log` 里 `START adb_enabled=1` | 上一轮的 1 没被清掉 | 正常，仍会触发 notify，`END` 应为 success=true |
| `END ... success=false` | `WRITE_SECURE_SETTINGS` 被撤销 | 重装后忘记 `pm grant`，见 [09](09-boot-launcher.md) |
| 设备管理器完全看不到设备 | 线/口/驱动问题，或设备没开机 | 换线换口；确认按住 10 秒开机 |

## 7. 什么时候该怀疑是硬件

只有同时满足这三条，才需要怀疑硬件/需要拆机：

1. 按住电源 10 秒，屏幕毫无变化；
2. 电脑上完全看不到 `VID_1949`（设备管理器/`lsusb` 都没有）；
3. 等 3 分钟仍无反应。

单个界面卡住、触摸失灵、微信读书闪退，**都不算**。先按 [14](14-recovery-and-rollback.md) 的自救流程走。
