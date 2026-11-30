# NOTICE

## 许可证范围

本仓库使用**双许可证**，按内容类型分别适用：

| 内容 | 许可证 | 文件 |
|---|---|---|
| 原创代码（`launcher/`、`scripts/`） | **MIT** | [`LICENSE`](LICENSE) |
| 原创文档（`docs/`、`README.md`、`README_EN.md`、各目录说明） | **CC BY 4.0** | [`docs/LICENSE-CC-BY-4.0.txt`](docs/LICENSE-CC-BY-4.0.txt) |

第三方项目只做引用、未复制代码，其许可证见 [`third-party/REFERENCES.md`](third-party/REFERENCES.md)。

本仓库不包含任何第三方专有二进制。

## 商标

- **Kindle**、**Fire OS**、**Amazon** 是 Amazon.com, Inc. 或其关联公司的商标。
- **微信读书**、**微信**、**WeChat**、**Tencent** 是腾讯控股有限公司或其关联公司的商标。
- **i.MX6**、**Freescale**、**NXP** 是 NXP Semiconductors 的商标。

本项目与上述公司**没有任何隶属、授权或背书关系**。

## 专有组件的处理

本仓库**不包含、不分发**以下内容：

- Kindle 原厂固件（`boot.img`、`system.img`、`recovery.img`、`mboot.bin`、`spl.imx` 等）
- Amazon 专有动态库与系统二进制
- 微信读书 APK 及其任何修改版
- 受版权保护的电子书内容
- 任何未获授权分发的闭源工具

仓库中出现的所有**厂商名称、型号、版本号、属性名**仅用于技术描述与兼容性说明。

## 设备标识

所有公开材料中的设备序列号、MAC 地址、内网 IP、账号昵称、书架内容均已替换或裁除：

- 设备序列号 → `[REDACTED_DEVICE_SERIAL]`
- MAC 地址 → `[REDACTED_MAC]`
- 私有 IP → `[REDACTED_IP]`
- 本机路径 → `[REDACTED_PATH]`
- 截图中的状态栏（含设备主人名）已整体遮盖，内容区（书架/账号）已裁除

## 第三方项目

本项目在调研阶段**阅读过**若干公开的同类项目，用于理解设备机制。**没有复制其代码**。
逐个说明见 `third-party/REFERENCES.md`。

## 安全与合规

本项目不涉及：

- 绕过 DRM 或破解付费内容
- 修改设备唯一标识（IDME / 序列号 / Fuse）
- 规避 Amazon 的服务端校验
- 分发任何破解工具

它只做一件事：在**自己拥有的设备**上，用官方公开的 Android 调试接口，安装一个第三方阅读应用并让它开机自启。

## 使用风险

改造需要拆机、焊接、执行 shell 命令。可能导致：

- 保修失效
- 设备变砖（HAB 校验失败后无法恢复）
- 数据丢失

**风险由操作者自行承担。**
