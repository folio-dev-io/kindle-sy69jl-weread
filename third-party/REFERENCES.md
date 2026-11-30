# 第三方参考项目

本项目在调研与实现过程中**阅读过**以下公开资料，用于理解设备机制、验证可行性。
**没有复制其中任何代码**，仓库内所有源码均为本项目自行编写。

---

## 1. Angels-Ray / Kindle_X_Migu

- 地址：https://github.com/Angels-Ray/Kindle_X_Migu
- 内容：Kindle 咪咕版折腾笔记（开 ADB、装第三方应用、U-Boot 变量、SSH）
- **许可证：仓库内未提供 LICENSE 文件 → 视为"保留所有权利"**
- 本项目如何使用：
  - 仅阅读，用来**确认设备存在 UART 与 `115200` 波特率**；
  - 确认 `/data/system/FACTORYMODE` 是开启 ADB 的官方后门（本项目尝试后失败，见 docs/06）；
  - **没有采用其 `fuse override` / `saveenv` 路线**（违反本项目"不刷机、不改 U-Boot 环境"的原则）；
  - **没有复制任何代码或文档文本**。
- 若你需要复用该仓库内容，请自行联系作者获得授权。

## 2. NightRain233 / kindle-migu-eink

- 地址：https://github.com/NightRain233/kindle-migu-eink
- 内容：同型号设备的墨水屏调优（KOReader 快刷、EPDC 面板计时、AI agent 排查手册）
- **许可证：MIT**
- 本项目如何使用：
  - 阅读其方法论，**交叉验证**"墨水屏刷新由系统 EPDC/AndE 决定、应用层无法直接控制"这一判断；
  - 未使用其 KOReader 适配补丁（本项目目标是微信读书）；
  - **没有复制代码**。如其代码对你有用，请遵循其 MIT 许可证并保留版权声明。

## 3. MollySophia / imx6_android_u-boot_kindle

- 地址：https://github.com/MollySophia/imx6_android_u-boot_kindle
- 内容：Kindle heisenberg（KT3）平台的 U-Boot 分支，增加引导 Android `boot.img` 与修复 fastboot
- **许可证：GPL-2.0+**（U-Boot 项目本身）
- 本项目如何使用：
  - **仅阅读**，用于理解 i.MX6 平台 U-Boot 的启动流程与 HAB 校验位置；
  - **没有使用、修改或分发其代码**；
  - 本项目不涉及任何 U-Boot 修改，因此不产生 GPL 衍生作品义务。

---

## 4. 其他公开资料

| 资料 | 用途 | 许可/性质 |
|---|---|---|
| Android 5.1.1 AOSP 源码（`SettingsProvider`、`UsbDeviceManager`、`WindowManagerService`） | 理解 `putInt` vs `update` 的权限差异、`BOOT TIMEOUT` 机制 | Apache-2.0 |
| U-Boot 官方文档 | 理解 `bootargs` / `bootcmd` / HAB | GPL-2.0+ |
| NXP i.MX6SL 参考手册（公开部分） | 确认 EPDC 与 UART 控制器 | 厂商文档 |
| Creative Commons BY 4.0 法律文本 | 文档许可证 | CC BY 4.0 |

---

## 5. 声明

如果你的项目出现在这里但你希望移除引用，请开 issue，会在 48 小时内处理。

如果你认为本仓库某处侵犯了你的版权，请提供具体文件与权利证明，会立即下架相关内容。
