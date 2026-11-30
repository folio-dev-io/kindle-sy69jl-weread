# CHANGELOG

本项目同时记录两类版本：

- **项目版本**（GitHub Release，如 `v1.0.0`）
- **启动器版本**（APK 的 `versionCode` / `versionName`）

---

## v1.0.0 — 2026-11-28

首次公开发布。对应启动器 **v1.9 / versionCode 10**。

### 新增

- 完整技术文档 18 篇（`docs/00` ~ `docs/17`）
- 启动器源码（6 个 Java 文件，无第三方依赖）
- 主机侧工具：TCP 命令通道、日志接收、串口监听、APK 构建
- 设备侧脚本：流式安装、环境探测
- 诊断脚本：开机耗时分析、日志脱敏、截图脱敏
- 脱敏后的真实日志与截图

### 已验证

- 开机自启动：多次冷启动通过（最近一次 2026-11-28）
- USB ADB 自恢复：4/4 冷启动，自举 3.096 s
- 微信读书 1.0.0：安装、登录、书架、正文、翻页
- 桌面与悬浮入口：五类场景全部通过
- 悬浮按钮拖动 / 持久化 / 长按复位

### 已知限制

见 `docs/17-known-limitations.md`。要点：微信读书锁 1.0.0；无自动清屏；无法改默认桌面；开机黑屏 68 s；断电后需按住电源 10 s。

---

## 启动器版本历史

### v1.9 — versionCode 10

- 悬浮按钮支持拖动，位置持久化（`SharedPreferences`）
- 长按 1.2 s 复位到默认位置
- 拖动 70 ms 节流，避免单核 CPU 被重绘拖死
- 新增 `BootLog`：logcat + `/sdcard/Android/data/.../files/boot.log` 双写
- `Boot` / `AdbBootstrap` 关键节点改为落盘记录

### v1.8 — versionCode 9

- 新增 `HomeActivity`：白底黑框三按钮桌面，`category.HOME`
- 新增 `FloatService`：常驻悬浮「桌面」按钮（`TYPE_SYSTEM_ALERT`）
- `Boot` 改为「先建桌面任务，再由桌面拉起微信读书」
- 解决"微信读书退不出来 / 找不到入口"

### v1.2 — versionCode 3

- 新增 `AdbBootstrap`：`BOOT_COMPLETED` 后写 `adb_enabled=1`
- 使用 `ContentResolver.update()` 而非 `Settings.Global.putInt()`
- 解决"每次重启 ADB 消失"

### v1.0 — versionCode 1

- 最小可用：`BOOT_COMPLETED` → `am start` 微信读书
- 冷启动 2/2 通过
- 已知问题：能进去，出不来

---

## 文档修订记录

| 日期 | 变更 |
|---|---|
| 2026-11-26 | 初版：设备调查、USB/Fastboot 路线排除 |
| 2026-11-27 | 补 UART、流式安装、微信读书部署 |
| 2026-11-27 | 补 ADB 持久化根因（`adb_cd.sh`） |
| 2026-11-28 | 补入口问题、悬浮窗、刷新与残影实测 |
| 2026-11-28 | 补开机耗时基线、关机黑屏定账、v1.9 验收 |
| 2026-11-30 | 整理为公开仓库，脱敏并重写为 18 篇结构化文档 |
