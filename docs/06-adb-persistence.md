# 06 · ADB 为什么每次开机都消失，以及怎么让它自己回来

这是整个项目最绕的一块。结论先行：

> Amazon 在每次开机时主动把 ADB 关掉；`adb_enabled` 这个设置本身也回到了 0。
> 唯一可靠的恢复点，是在 `BOOT_COMPLETED` 之后**重新制造一次 `adb_enabled` 的设置变更通知**。

## 1. 现象

| 时间点 | `adb_enabled` | `adbd` | USB PID |
|---|---|---|---|
| 手动开启 ADB 后 | 1 | running | 0252 |
| 关机再开机 | **0** | stopped | 0251 |
| 再执行一次 `settings put global adb_enabled 1` | 1 | running | 0252 |

`settings.db` 里存的确实是 1，但开机后读出来是 0。**说明有东西在开机过程中主动改它。**

## 2. 根因链（A 级，逐环有证据）

### 2.1 U-Boot 到 Android 之间：ADB 曾经短暂存在过

USB 抓包/设备管理器记录（一次完整开机）：

```
22:52:48.849  PID_0252    ← 只存在 1.4 秒
22:52:50.259  PID_0251
22:54:20.982  PID_0252    ← 真正的 adbd
```

第一次 0252 是**假阳性**：`init` 启动 USB gadget 时，读的是上一次遗留的 `persist.sys.usb.config = mtp,adb`，所以先枚举成了带 ADB 的配置。

1.4 秒后它被改成 0251，说明**有人在这期间把 adb 从配置里摘掉了**。

### 2.2 摘掉 adb 的是 Amazon 自己的开机脚本

`init.rc` 里有一个一次性服务：

```
service fosflags /system/bin/sh /system/etc/init.fosflags.sh
    class core
    user root
    oneshot
```

`init.fosflags.sh` 调用 `/system/bin/adb_cd.sh`，后者判断：

```sh
if [ "$(getprop ro.build.tags)" = "release-keys" ]; then
    echo closed
    unset_adb_persistent_property
fi
```

本机 `ro.build.tags = release-keys`，于是走 `closed` 分支，`unset_adb_persistent_property` 把 `persist.sys.usb.config` 里的 `adb` 摘掉。

这解释了假 0252 的 1.4 秒。

### 2.3 但 `adb_enabled` 为什么也变成 0？

`UsbDeviceManager` 在启动时以 `persist.sys.usb.config` 是否包含 `adb` 作为 `mAdbEnabled` 的初值。当它发现配置里没有 adb 时，会把这个状态**回写到 `Settings.Global.ADB_ENABLED`**，于是设置也变成 0。

之后它只监听 `AdbSettingsObserver`：

```java
// UsbDeviceManager$AdbSettingsObserver
public void onChange(boolean selfChange) {
    boolean enable = Settings.Global.getInt(mContentResolver,
            Settings.Global.ADB_ENABLED, 0) == 1;
    mHandler.sendMessage(MSG_SET_ADB_ENABLED, enable);
}
```

**只有在 `ADB_ENABLED` 发生 `notifyChange` 时才会重新下发 USB 配置。** 开机过程中没人发这个通知，所以 `adbd` 永远不会起来——哪怕你手动把值写回 1（`settings put` 会发通知，所以手动有效；但如果只是直接改数据库文件就不行）。

### 2.4 唯一豁免：`/data/system/FACTORYMODE`

`adb_cd.sh` 里有一条豁免：

```sh
if [ -f /data/system/FACTORYMODE ]; then
    echo factory
    enable_adb_persistent_property
fi
```

存在这个文件就保留 ADB。但本项目试过 **7 条路径**都无法创建它：

| 路径 | 结果 |
|---|---|
| 串口 shell `touch` | `shell` 域无权限写 `/data/system` |
| `adb push` 到该目录 | `adbd` 域同样被拒 |
| `run-as` 其他应用 | 无 debuggable 应用可借 |
| `setenforce 0` | 无权限 |
| `adb root` | 该固件不支持 |
| `remount /system` 后改脚本 | 拒绝 |
| `/sbin/su` | 不存在 |

结论：**这条路走不通，不要再试。**

## 3. 解决方案：在 BOOT_COMPLETED 里制造一次真实变更

启动器的 `AdbBootstrap` 做三件事：

1. 读 `init.svc.adbd`，若已 running 则跳过（避免覆盖安装时打断正在用的 ADB）；
2. `ContentResolver.update()` 把 `adb_enabled` 写成 `"1"`（走 `WRITE_SECURE_SETTINGS`，无 AppOps 拦截）；
3. 轮询 `init.svc.adbd`，最多 5 秒；若没起来，做一次 `0 → 1` 真实跳变兜底（最多 4 轮），**末尾无条件写回 1**，绝不把值停在 0。

### 为什么用 `ContentResolver.update()` 而不是 `Settings.Global.putInt()`

见 [05 · 5.1/5.2](05-android-environment.md)：`putInt()` 在 5.1 走 `call()` 快速路径，会被 AppOps 拦掉，且异常信息误导。

### 为什么不需要先写 0

SQLite `UPDATE` 不比较新旧值，`count > 0` 就会 `sendNotify`。所以直接写 `"1"` 就能触发监听者，省掉一次 USB 闪断。

## 4. 实测结果

### 4.1 四次冷启动，四次成功

| 次数 | 日期 | 结果 | 自举耗时 |
|---|---|---|---|
| 1 | 2026-11-27 | 通过 | ~3.4 s |
| 2 | 2026-11-27 | 通过 | ~3.2 s |
| 3 | 2026-11-27 | 通过 | ~3.0 s |
| 4 | 2026-11-28 | 通过 | **3,096 ms** |

### 4.2 落盘日志（第四次，A 级）

```
22:54:19.533  boot: HomeActivity shown, weread will auto-launch
22:54:19.536  BOOT_COMPLETED home=true -> adb bootstrap scheduled
22:54:19.541  thread start
22:54:19.578  START adb_enabled=0 adbd=stopped
22:54:22.655  END after=1 adbd=running sys.usb=mtp,adb persist.usb=mtp,adb
              state=mtp,adb success=true cost=3096ms
```

四个关键事实：

- **`START adb_enabled=0`**：第四次确认开机初值就是 0，不是"碰巧一直是 1"。
- `after=1`：写入成功。
- `adbd=running`、`sys.usb=mtp,adb`：USB 配置真的切过去了。
- 22:54:22.655 与 USB PID 变 0252 的 22:54:20.982 基本对齐（毫秒级差异来自 adb 轮询间隔）。

### 4.3 验收判据（重要，曾经判错）

**不能以"看到 0252"作为 ADB 就绪的判据**，因为开机早期有一个 1.4 秒的假 0252。

正确判据（任选其一）：

```bash
# 1) 0252 持续 10 秒以上（设备管理器或 lsusb 观察）
# 2) adb 能列出设备
adb devices
# 3) adbd 真的在跑
adb shell getprop init.svc.adbd   # → running
```

## 5. TCP ADB：为什么不能自启

目标：拆掉 USB 线后仍能通过 Wi-Fi 维护。

思路是让 `adbd` 监听 5555，需要写 `service.adb.tcp.port`。实测：

```
$ setprop service.adb.tcp.port 5555
（静默丢弃，读回为空）
```

查 `/property_contexts`：

```
service.adb.tcp.port   u:object_r:shell_prop:s0
```

`shell_prop` 只允许 `shell` 与 `adbd` 域写入。应用（`untrusted_app`）写不了，反射调用 `SystemProperties.set()` 得到 `InvocationTargetException`。

`persist.adb.tcp.port` 呢？**该属性在这台固件里未定义**，写了也是静默丢弃。

### 能用的是什么

手动（需要先有 USB 连接）：

```bash
adb tcpip 5555
adb connect <device-ip>:5555
```

这条命令之所以有效，是因为它由 `adbd`（daemon 本身）去设置端口，而不是应用。

**结论：TCP ADB 可以作为"人在电脑前时的临时无线维护"手段，但无法做成开机自启。** 本项目最终没有依赖它。

## 6. 一句话总结

> ADB 在这台机器上不是"开关"，而是"每次开机都要重新点一次火"。
> 点火的唯一位置是 `BOOT_COMPLETED` 之后的 `adb_enabled` 变更通知，唯一可行的写法是 `ContentResolver.update()`。
