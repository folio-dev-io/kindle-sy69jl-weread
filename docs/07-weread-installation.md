# 07 · 微信读书的版本选择、安装与登录

## 1. 目标应用

| 项目 | 值 |
|---|---|
| 包名 | `com.tencent.weread.eink` |
| 入口 Activity | `com.tencent.weread.LauncherActivity` |
| 版本类型 | **E-Ink 专版**（不是手机版） |
| 最终安装版本 | **1.0.0** |
| 安装包大小 | 27,479,161 B |
| 安装耗时 | 116.76 秒（流式安装，含 dex 优化） |

必须是 E-Ink 专版：手机版的刷新策略、动画、对比度都是为 LCD 设计的，在墨水屏上会闪得无法阅读。

## 2. 版本筛选（这是本项目最大的取舍）

| 版本 | 大小 | minSdk | 结果 | 原因 |
|---|---|---|---|---|
| 1.9.3 | 37,399,000 B | 19 | ❌ `INSTALL_FAILED_DEXOPT` | dex2oat 阶段失败；原因判断为内存不足（B 级，见 [08](08-dexopt-troubleshooting.md)） |
| 1.9.5 | — | 19 | ❌ 同上 | 同上（未单独统计该版本的 dex 数量） |
| 1.9.9 / 2.1.x | — | **23 / 24** | ❌ `INSTALL_FAILED_OLDER_SDK` | API 22 < minSdk，`PackageManagerService` 直接拒 |
| **1.0.0** | **27,479,161 B** | **19** | ✅ **成功** | 包体比 1.9.3 小约 10 MB，dex2oat 峰值内存更低（B 级解释） |

### 为什么不是"再试试更高版本"

1.9.9 及以上是 minSdk 硬门槛，**与签名、ABI、内存全都无关**，在 `PackageManagerService` 的版本检查阶段就被拒。不要浪费时间。

1.9.3 / 1.9.5 大概率卡在 dexopt 的内存门槛，理论上可以通过降低 dexopt 强度装进去（`pm.dexopt.install=interpret-only`），但那需要改系统属性，而 `setprop` 在这台机器上被 SELinux 静默拒绝（见 [05 · 2.2](05-android-environment.md)）。

**结论：在这台机器上，1.0.0 是唯一可行的版本。** 详见 [08](08-dexopt-troubleshooting.md)。

## 3. 安装：流式，不落地

```sh
# 设备侧（通过串口或 TCP 命令通道执行）
SIZE=27479161
SID=$(pm install-create -r -S $SIZE | sed 's/.*\[\([0-9]*\)\].*/\1/')
busybox wget -q -O - http://<PC>:8000/weread-1.0.0.apk \
    | pm install-write -S $SIZE $SID base -
pm install-commit $SID
```

成功回显形如：

```
Success: streamed 27479161 bytes
Success
```

### 三个注意点

1. **`-S` 必须准确**。字节数不对会在 `install-write` 阶段挂住或报 `INSUFFICIENT_STORAGE`。
2. **`wget` 必须 `-q`**。否则进度条会刷爆串口（见 [03 · 坑 4](03-uart-connection.md)）。
3. **一次只装一个**。`install-create` 会持有 session，失败要 `pm install-abandon $SID` 清理，否则残留 session 会占空间。

### 失败后的清理

```sh
pm install-abandon $SID
rm -f /sdcard/Download/tmp/*.tmp     # 部分版本会在临时目录留残片
```

本项目曾清理过 7.4 MB 的孤片。

## 4. 登录

E-Ink 版微信读书的登录方式是**微信扫码授权**：

1. 设备上点「微信登录」，屏幕出现二维码；
2. 用手机微信扫码，手机上确认；
3. 设备自动拉取书架。

**不需要在 Kindle 上安装微信**，也不需要输入账号密码。二维码有时效（约 2 分钟），过期点刷新即可。

### 换账号

可以换，路径是：

```
我的 → 设置 → 退出登录 → 微信登录 → 手机扫码
```

退出登录不会清除已下载的书籍缓存，但会清空本地阅读进度同步状态。换账号后书架会重新拉取。

## 5. 更新弹窗

某次启动时出现过 1.9.5 的更新提示。取证结论（来自 App 自身日志 `/sdcard/tencent/weread/log/wr.log`）：

- 服务端下发的 `appVersionOutNotice = 0`，即**当前不下发强制更新**；
- 弹出的是"可选更新"提示，不是强制阻断；
- 没有发现静默下载行为。

### 万一弹窗再来

```bash
# 1) 强制停掉
adb shell am force-stop com.tencent.weread.eink
# 2) 清掉可能残留的下载临时文件
adb shell rm -f /sdcard/Download/tmp/*.tmp
# 3) 重启应用（或直接用桌面上的「重启微信读书」）
adb shell am start -n com.tencent.weread.eink/com.tencent.weread.LauncherActivity
```

**不要**去点"立即更新"——它下载的新版本会因为 minSdk 或 dexopt 装不上，白白浪费流量和时间，还可能留下损坏的下载缓存。

## 6. 已知的应用层限制

| 限制 | 说明 |
|---|---|
| 版本锁死 | 只能用 1.0.0，界面比新版简陋，部分新功能没有 |
| 无退出按钮 | 书架页没有"退出应用"入口，只能靠返回键或外部启动器 |
| 返回键是双击退出 | 连按两次才退出，单击无效（这是 App 的行为，不是系统） |
| 首屏加载慢 | 单核 792 MHz，冷启动到书架约 7–10 秒 |
| 图片页残影重 | 整屏深色块的页面是残影大户（见 [12](12-ghosting-optimization.md)） |
