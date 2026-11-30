# Launcher

一个约 500 行的 Android 应用，做四件事：

1. **开机自启**：接收 `BOOT_COMPLETED`，拉起自制桌面，再由桌面拉起微信读书；
2. **提供桌面**：白底黑框三个大按钮（微信读书 / Kindle 图书馆 / 重启微信读书）；
3. **提供出口**：常驻悬浮「桌面」按钮（可拖动、可复位）；
4. **恢复 ADB**：在独立线程里把 `adb_enabled` 写回 1，触发 `adbd` 启动。

没有任何第三方依赖，只用 Android framework API 21–22。

## 文件

| 文件 | 职责 |
|---|---|
| `Boot.java` | `BOOT_COMPLETED` 接收器，决定先桌面还是先阅读器 |
| `HomeActivity.java` | 自制桌面，`category.HOME`，带 `auto_weread` 延时拉起 |
| `FloatService.java` | 悬浮按钮（`TYPE_SYSTEM_ALERT`），短按回桌面/拖动换位/长按复位 |
| `AdbBootstrap.java` | ADB 自恢复核心，`ContentResolver.update()` 写 `adb_enabled` |
| `BootLog.java` | logcat + 私有外部目录双写，绕开 64 K 日志缓冲 |
| `Starter.java` | 直接 `am start` 微信读书，作为兜底 |

## 构建

需要：

- JDK 17（`javac` 用 `-source 8 -target 8` 编译）
- Android build-tools（`d8`、`aapt2`、`zipalign`、`apksigner`）
- 一个 `android.jar`（API 21 或更高，只用来编译，不打包）

一条命令：

```bash
python ../scripts/host/build_launcher_apk.py \
  --src ./source \
  --out ./weread-starter.apk \
  --android-jar /path/to/android.jar \
  --build-tools /path/to/build-tools/34.0.0 \
  --jdk /path/to/jdk-17 \
  --keystore ./my-release.p12 \
  --alias mykey \
  --storepass-env KS_PASS
```

密码通过环境变量传入（`--storepass-env` 指定变量名），**不要写在命令行或脚本里**。

## 安装

```bash
adb install -r weread-starter.apk

# 两条授权，缺一不可
adb shell pm grant com.kindleboot.launcher android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.kindleboot.launcher SYSTEM_ALERT_WINDOW allow

# 启动桌面
adb shell am start -n com.kindleboot.launcher/.HomeActivity
```

## 自定义

| 想改什么 | 改哪里 |
|---|---|
| 开机启动别的应用 | `Starter.java` 里的包名/Activity |
| 桌面按钮文案 | `HomeActivity.java` |
| 悬浮按钮默认位置 | `FloatService.java` 的 `DEF_X_DP` / `DEF_Y_DP` |
| 自动拉起延时 | `HomeActivity.java` 的 1200 ms |

## 注意

- `HomeActivity` 声明了 `category.HOME`，理论上可以被选为默认桌面；但在这台固件上没有选择界面，实际仍由 systemui 提供 Home。保留该声明是为了让 `startActivity` 行为更接近桌面。
- 悬浮窗必须 `appops allow`，否则 `addView()` 抛 `BadTokenException`。
- `WRITE_SECURE_SETTINGS` 是按 uid 授予的，**卸载重装后必须重新 `pm grant`**。
