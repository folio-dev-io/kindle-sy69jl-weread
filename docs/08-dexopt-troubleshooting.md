# 08 · `INSTALL_FAILED_DEXOPT` 的真实根因

## 1. 现象

装微信读书 1.9.3 时：

```
Failure [INSTALL_FAILED_DEXOPT: Package couldn't be installed in
/data/app/com.tencent.weread.eink-1: Failed to extract dex]
```

同一台机器上，12,691 B 的自研 APK 能装，27 MB 的 1.0.0 也能装，偏偏 37 MB 的 1.9.3 装不上。

## 2. 先排除的"常见嫌疑"

| 嫌疑 | 验证方式 | 结论 |
|---|---|---|
| 磁盘空间不足 | `df /data` | 排除，剩余数 GB |
| 传输不完整 | 两次写入均 `write_rc=0`，字节数与源文件一致 | 排除 |
| 权限不足 | `pm install-create` 正常创建 session | 排除 |
| 签名问题 | 1.0.0 同签名可装 | 排除 |
| ABI 不匹配 | 同为 armeabi-v7a | 排除 |
| APK 损坏 | 电脑端 `aapt dump badging` 正常 | 排除 |

## 3. 真实根因：dex2oat 阶段内存不足

关键证据是安装瞬间的内存快照：

```
Mem: 509944 total, free 13416
```

**整机只剩 13 MB 空闲内存。**

`INSTALL_FAILED_DEXOPT` 发生在 `dex2oat` 阶段：`pm` 会 fork 一个 `dex2oat` 子进程，对 APK 里的每个 dex 做 AOT 编译。1.9.3 有 11+ 个 dex，编译过程需要：

- 子进程自身的内存；
- 每个 dex 的中间表示；
- 输出 oat 文件的缓冲。

在 498 MB 总内存、日常只剩 13 MB 余量的机器上，`dex2oat` 会被 **lowmemorykiller** 杀掉，`pm` 看到子进程异常退出，就返回 `INSTALL_FAILED_DEXOPT`。

> 证据等级说明：内存快照是 A 级；"lowmemorykiller 杀掉了 dex2oat"这一环是 B 级——它能完整解释现象，但本项目**没有抓到 `logcat` 里 `lowmemorykiller` 的击杀记录**（64K 日志缓冲 + 安装期间日志洪峰，记录已丢失）。要升级为 A 级，需要在安装瞬间用 TCP 日志通道持续抓 `logcat | grep -E "dex2oat|lowmemorykiller"`。

## 4. 为什么不能靠"降低编译强度"绕开

标准解法是让 dex2oat 少干活：

```sh
setprop pm.dexopt.install interpret-only
# 或
setprop dalvik.vm.dex2oat-filter verify-none
```

本机实测：

```
$ setprop dalvik.vm.dex2oat-filter verify-none
$ echo $?
0
$ getprop dalvik.vm.dex2oat-filter
（空）
```

**返回 0，值没变。** SELinux 拒绝时属性服务不报错，静默丢弃（见 [05 · 2.2](05-android-environment.md)）。

`dalvik.vm.dex2oat-Xmx` 同样被 AVC 拒绝。

所以这条路在本机不存在。

## 5. 最终解法：换一个更小的包

1.0.0 只有 27,479,161 B，dex 数量少，`dex2oat` 峰值内存落在可用范围内，**116.76 秒装完**。

```
Success: streamed 27479161 bytes
Success
```

这不是"绕过问题"，而是"在约束内选可行解"。

## 6. 如果一定要装更高版本，有哪些未验证的方向

按可行性排序，**均未在本项目验证**，仅供参考：

| 方向 | 做法 | 风险 |
|---|---|---|
| 释放内存后再装 | 装之前 `am force-stop` 掉微信读书/Kindle 框架，`echo 3 > /proc/sys/vm/drop_caches`（需权限） | drop_caches 需要 root，做不到 |
| 分 dex 安装 | 拆包，逐个 dex 安装 | 破坏签名，不可行 |
| 先装空壳再补 dex | 同上 | 不可行 |
| 提高 zygote 堆 | 改 `build.prop` | 需要 remount /system，拒绝 |
| 用 `pm install --dexopt` 参数 | 5.1 的 `pm` 不支持 per-package dexopt 覆盖 | 无解 |

**结论：在这台机器上，"装更高版本"目前没有可行路径。** 如果你只是想要新版界面，建议放弃，或者换设备。

## 7. 可复用的排查顺序

遇到 `INSTALL_FAILED_DEXOPT`，按这个顺序查，能省很多时间：

1. **看内存**：`free` / `dumpsys meminfo`。剩余 < 30 MB 基本就是这个原因。
2. **看 dex 数量**：`unzip -l app.apk | grep 'classes.*dex' | wc -l`。> 5 个就要警惕。
3. **看 minSdk**：`aapt dump badging app.apk | grep sdkVersion`。比设备 API 高就直接放弃。
4. **抓安装期日志**：一定要用持续日志通道，不要用 `logcat -d`（缓冲会被冲掉）。
5. **别急着怀疑签名/权限**：这两类问题的报错信息完全不同（`INSTALL_FAILED_UPDATE_INCOMPATIBLE` / `SecurityException`）。
