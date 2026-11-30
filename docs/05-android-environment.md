# 05 · Android 环境与权限边界

> **v1.0.1 修订说明**：早期 README 用"全程 UID 2000 / shell 域"概括了本项目的权限状态，这个说法**只对 USB ADB 成立**。UART console 的 UID 是 0。本版把两条通道分开描述。实测的 `id` 输出、SELinux 行为、属性写入结果均未改动。

## 1. 命令通道与权限边界

### 1.1 两条通道的身份差异

本项目用过两条命令通道，它们的身份**不一样**，不能混为一谈：

| 项目 | UART Console | USB ADB Shell |
|---|---|---|
| 接入方式 | 串口 `ttymxc0` @ 115200 | `adb` 协议（USB） |
| 用户 ID | **uid=0（root）** | **uid=2000（shell）** |
| SELinux 域 | `u:r:shell:s0` | `u:r:shell:s0` |
| 可写 `/system` | ❌ 不能（SELinux 拒绝） | ❌ 不能 |
| 可改 `dalvik.*` 属性 | ❌ 不能（静默丢弃） | ❌ 不能 |
| 可 `adb root` | 不适用 | ❌ 不能 |

**关键结论：UART console 是"UID 0 + shell 域"的受限 root，不是完整的 root。**

- UID 0 让它能读很多 `/proc`、`/sys` 节点，也能看到完整的启动日志；
- 但 SELinux 域是 `shell`，不是 `su`/`magisk`，所以 `remount /system`、`setprop dalvik.*`、写 `/data/system/FACTORYMODE` 这些操作**全部被拒绝**；
- 本项目**没有安装 Magisk、没有 `su`、没有 permissive、没有不受限制的 root ADB**。

这也是为什么第 17 阶段尝试的七条提权路径（`setenforce 0`、`adb root`、`remount /system`、`/sbin/su`、`FACTORYMODE` 等）全部失败——问题不在 UID，在 SELinux 域。

### 1.2 USB ADB 侧的实际身份

`adb shell id` 的实测输出：

```
uid=2000(shell) gid=2000(shell) groups=1003(graphics),1004(input),1007(log),
1011(adb),1015(sdcard_rw),1028(sdcard_r),3001(net_bt_admin),3002(net_bt),
3003(inet),3006(net_bw_stats) context=u:r:shell:s0
```

| 事实 | 含义 |
|---|---|
| `uid=2000(shell)` | 不是 root。所有"提权"思路从这里就要放弃 |
| `context=u:r:shell:s0` | SELinux 域是 `shell`，比 `untrusted_app` 宽，但远不到 `su` |
| `adb` 组 | 可以通过 ADB 连接，但不能 `adb root` |
| `sdcard_rw` | 能读写 `/sdcard`，但**不能**写 `/system`、`/data` 大部分目录 |

在没有 root 的前提下，能做的事情只有三类：

1. 调用 `pm` / `am` / `settings` / `input` 等系统命令；
2. 读写 `/sdcard` 与 `/data/local/tmp`；
3. 通过 `run-as` 进入 debuggable 应用（本项目未使用）。

> 注意：**上面这些能力在 UART console 上同样受 SELinux 限制**，UID 0 并不会让它们变多。唯一的差别是 UART 能读更多只读节点、能看完整启动日志。

## 2. 两个"看起来能做、实际做不了"的操作

### 2.1 `remount /system rw`

```
$ mount -o remount,rw /system
mount: Operation not permitted
```

SELinux 直接拒绝。这也是"装 dropbear 拿 root"路线在本机走不通的原因。

### 2.2 `setprop` 改 dalvik 参数

```
$ setprop dalvik.vm.dex2oat-filter verify-none
$ echo $?
0
$ getprop dalvik.vm.dex2oat-filter
（空）
```

**返回码是 0，但值没变。** 属性服务在 SELinux 拒绝时**不报错**，静默丢弃。这是个非常危险的陷阱：脚本看起来"成功"了，实际什么都没发生。

> 教训：在这台机器上，**任何 `setprop` 之后都必须 `getprop` 读回校验**，不能信返回码。

## 3. 安装 APK：为什么必须走 stdin

### 3.1 常规路径为什么不行

常规安装是 `adb install app.apk`，它会把 APK 先推到 `/data/local/tmp`，再由 `pm` 读取。

但本项目在改造期**没有 ADB**（ADB 是后来才打通的），只有串口 console。串口 console 虽然 UID 是 0，但 SELinux 域同样是 `shell`，**写不了 `/data` 的大部分目录**；而且串口本身也无法高效传输 27 MB 文件，`pm install` 又需要一个可读路径。

### 3.2 突破口：`pm` 原生支持从 stdin 读包

对 `/system/framework/pm.jar` 做字符串检索，发现：

```
'  be '-' to read from stdin'
'4    -S: size in bytes of package, required for stdin'
```

即 Android 5.1 的 `pm` 支持：

```sh
SID=$(pm install-create -r -S <总字节数> | sed 's/.*\[\([0-9]*\)\].*/\1/')
busybox wget -q -O - http://<PC>:8000/app.apk | pm install-write -S <字节数> $SID base -
pm install-commit $SID
```

这条路径的好处：

- **不落地文件**，绕开"SELinux 不让写目录"的限制；
- 传输与安装在同一根管道里完成，设备存储不产生临时副本；
- 失败时 `install-abandon` 即可清理，无残留。

实测用 12,691 B 的自研 APK 验证，返回 `Success: streamed 12691 bytes`，随后用 37,399,000 B 的微信读书 APK 复现成功（`write_rc=0`）。

> 这是一个方法论上的转向：原计划是"抢 U-Boot → 内存补丁 → permissive → 常规安装"，后来证明 U-Boot 自动启动窗口太短、permissive 路线不可行。**改成流式安装后，反而更安全**——不碰内存、不碰分区。

## 4. 权限：两个反直觉的实测结果

这一节是后面 [06-adb-persistence](06-adb-persistence.md) 的基础，结论都来自 `dumpsys package` 与实机调用。

### 4.1 `WRITE_SECURE_SETTINGS` 竟然可以 `pm grant`

正常 AOSP 里，`WRITE_SECURE_SETTINGS` 的保护级别是 `signature|privileged`，第三方应用拿不到。

本机实测：

```
$ pm grant com.kindleboot.launcher android.permission.WRITE_SECURE_SETTINGS
（无输出，无报错）

$ dumpsys package com.kindleboot.launcher | grep WRITE_SECURE
android.permission.WRITE_SECURE_SETTINGS: granted=true
```

权限定义（`dumpsys package`）：

```
android.permission.WRITE_SECURE_SETTINGS
  protectionLevel=signature|system|development|amazon|trustlevel1
```

其中 **`development`** 这一项是关键：Amazon 加了这个 flag，使得通过 `pm grant` 可以授予。这是本机能做成 ADB 自恢复的前提。

> 这个行为**不属于 AOSP 标准**，只在这类定制固件上成立。换一台设备请重新验证。

### 4.2 `WRITE_SETTINGS` 被降级成 `normal`

```
android.permission.WRITE_SETTINGS
  protectionLevel=normal
```

Amazon 把它降成了 `normal`，意味着**只要在 Manifest 里声明就自动授予**，不需要用户去设置页手动开。

听起来是好事，但它带来了一个陷阱，见下一节。

## 5. 写设置的两条路径，只有一条能用

目标：把 `Settings.Global.ADB_ENABLED` 从 0 写成 1。

### 5.1 `Settings.Global.putInt()` —— 失败，且报错具有误导性

```java
Settings.Global.putInt(resolver, Settings.Global.ADB_ENABLED, 1);
```

实机抛：

```
java.lang.SecurityException: Permission denial: writing to settings requires
android.permission.WRITE_SETTINGS
```

**注意这句话是误导性的**：我们已经通过 `normal` 自动拿到了 `WRITE_SETTINGS`。真实原因在源码里——Android 5.1 的 `SettingsProvider.call()` 走 `CALL_METHOD_PUT_GLOBAL` 快速路径，这条路径除了检查 `WRITE_SETTINGS`，还要过 **AppOps `OP_WRITE_SETTINGS`**。AppOps 不允许时，异常信息仍然只提 `WRITE_SETTINGS`。

### 5.2 `ContentResolver.update()` —— 成功

```java
Uri uri = Settings.Global.getUriFor(Settings.Global.ADB_ENABLED);
ContentValues v = new ContentValues();
v.put(Settings.NameValueTable.VALUE, "1");
int rows = resolver.update(uri, v, null, null);   // rows = 1
```

这条路走 `SettingsProvider.update()` → `checkWritePermissions()`，检查的是 **`WRITE_SECURE_SETTINGS`**，并且**没有 AppOps 拦截**。

因为 4.1 里我们已经拿到了 `WRITE_SECURE_SETTINGS`，所以这条路通。

### 5.3 一个有用的副作用：不需要先写 0

SQLite 的 `UPDATE` **不比较新旧值**。只要 `count > 0`，`SettingsProvider.update()` 就会 `sendNotify(uri)`。

也就是说：**即使 `adb_enabled` 已经是 1，再 `update` 一次 `"1"` 也能触发监听者**。

这一点很重要——它让我们不需要制造 `1 → 0 → 1` 的闪断（那会白白让 USB 断开重连一次）。

## 6. 权限清单（启动器实际声明）

```xml
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
<uses-permission android:name="android.permission.WRITE_SECURE_SETTINGS" />
<uses-permission android:name="android.permission.WRITE_SETTINGS" />
<uses-permission android:name="android.permission.KILL_BACKGROUND_PROCESSES" />
<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
```

其中 `WRITE_SECURE_SETTINGS` 需要装机后手动 `pm grant` 一次（见 [09](09-boot-launcher.md)），其余为自动授予或首次使用时申请。

`SYSTEM_ALERT_WINDOW`（悬浮窗）需要额外一条 AppOps：

```sh
appops set com.kindleboot.launcher SYSTEM_ALERT_WINDOW allow
```

否则 `addView()` 会抛 `BadTokenException`。
