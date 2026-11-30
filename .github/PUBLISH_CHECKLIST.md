# 发布前检查清单（阶段 E）

> 这张表在切换 Public 之前逐项确认。**任何一项为"否"都不发布。**

## 一、内容与隐私

| 检查项 | 结果 | 说明 |
|---|---|---|
| 个人资料脱敏 | ✅ | 截图状态栏整条遮盖（含设备主人名），内容区裁除 |
| 设备序列号脱敏 | ✅ | `G00...` → `[REDACTED_DEVICE_SERIAL]`，扫描 0 命中 |
| MAC 地址脱敏 | ✅ | 扫描 0 命中 |
| 内网 IP 脱敏 | ✅ | 仅保留 RFC 5737 文档保留地址（192.0.2.x） |
| 账号/书架/昵称 | ✅ | 全部裁除，未出现在任何文件 |
| Windows 用户路径 | ✅ | 扫描 0 命中 |
| 邮箱地址 | ✅ | 扫描 0 命中 |

## 二、密钥与凭据

| 检查项 | 结果 | 说明 |
|---|---|---|
| 密码 / Token 扫描 | ✅ | `ghp_` / `AKIA` / `xox` 等前缀 0 命中 |
| PEM / OpenSSH 私钥 | ✅ | 0 命中 |
| keystore（`.p12` / `.jks`） | ✅ | 已被 `.gitignore` 排除，未入库 |
| ADB 密钥 | ✅ | 相关关键字仅在 `.gitignore` 规则中出现，仓库内无密钥文件 |
| Git 历史中是否曾出现敏感信息 | ✅ | 首次 `git add` 之前已完成全部脱敏；历史共 6 次提交，无一次包含敏感内容（提交作者统一为账号 noreply 地址） |

> 关键：**敏感信息一旦进入 commit，即使之后删除，历史里仍然存在。** 本项目在第一次 `git add` 之前完成全部脱敏，历史干净。

## 三、版权与许可证

| 检查项 | 结果 | 说明 |
|---|---|---|
| 专有固件 | ✅ | 无 `.img` / `.bin` / `.mbn` 入库 |
| Amazon 二进制 | ✅ | 无 `.so` / 系统库 |
| 微信读书 APK | ✅ | 无 `.apk` |
| 第三方代码 | ✅ | 未复制任何第三方代码，仅引用链接 |
| 第三方许可证核查 | ✅ | Angels-Ray 无 LICENSE（仅引用）；NightRain233 MIT；MollySophia GPL-2.0+（未使用其代码） |
| 本项目许可证 | ✅ | MIT（代码）+ CC BY 4.0（文档） |

## 四、仓库质量

| 检查项 | 结果 |
|---|---|
| README 中文 | ✅ |
| README 英文 | ✅ |
| 文档 18 篇齐全 | ✅ |
| 内部链接无死链 | ✅ 脚本遍历全部 `](...)` 相对链接，0 死链 |
| 图片可显示 | ✅（相对路径，2 张脱敏 PNG） |
| CHANGELOG | ✅ |
| CITATION.cff | ✅ 仓库地址与账号已填（`folio-dev-io`） |
| Topics（≤20，小写连字符） | ✅ 18 个已设置 |
| 许可证被 GitHub 识别 | ✅ 侧栏显示 MIT License |
| Release 说明 | ✅（`.github/RELEASE_NOTES_v1.0.0.md`） |

## 五、可复现性

| 检查项 | 结果 | 说明 |
|---|---|---|
| 构建脚本可跑通 | ✅ | 用 JDK 17 + build-tools 34 实测产出 29,075 B APK，与发布版本一致 |
| 脚本无硬编码本机路径 | ✅ | 全部改为参数/环境变量 |
| 密码不进入命令行 | ✅ | `--ks-pass env:KS_PASS`，日志中 `<redacted>` |
| 隐私扫描可复跑 | ✅ | `scripts/diagnostics/privacy_scan.py` |

## 六、用户确认记录

| 项目 | 结果 |
|---|---|
| GitHub 用户名 | `folio-dev-io` ✅ 已确认 |
| 许可证组合 | **MIT（代码）+ CC BY 4.0（文档）** ✅ 已确认 |
| 仓库名 | `kindle-sy69jl-weread` ✅ 已确认 |
| 转为 Public | ⏳ 等用户看完全部内容后一次性确认 |

## 七、私有暂存状态

| 项目 | 值 |
|---|---|
| 仓库地址 | `https://github.com/folio-dev-io/kindle-sy69jl-weread` |
| 可见性 | Private |
| 文件数 | 56 |
| 仓库体积 | < 400 KB |
| 认证方式 | GitHub CLI 浏览器授权，token 存于 Windows 凭据管理器 |
| 提交作者 | `folio-dev-io <362910186+folio-dev-io@users.noreply.github.com>` |
