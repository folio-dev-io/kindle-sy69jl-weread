# 09 · 启动器：让"没有入口"的设备有入口

## 1. 问题：四个结构性限制叠加

改造完成后，微信读书装进去了、也能跑，但**用户找不到它**。原因是四件事同时成立：

| # | 限制 | 实测证据 |
|---|---|---|
| 1 | Kindle 桌面是书架 `EinkLibraryActivity`，**不显示第三方应用** | 装完微信读书后桌面无任何变化 |
| 2 | 真正的 Home 是 `com.android.systemui/.statusbar.phone.E3osLauncherActivity`，**嵌在 systemui 里** | `dumpsys activity` 里 HOME intent 指向它 |
| 3 | 整机**只有一个电源键**，没有返回/Home 键 | 硬件事实 |
| 4 | 微信读书书架页**没有任何退出入口**，返回键是**双击退出** | 单击返回无反应，连按两次才退出 |

更糟的是：从 Kindle 图书馆按返回键**完全无响应**，用户会被困在里面。

### 为什么不能"改默认桌面"

| 常规做法 | 本机结果 |
|---|---|
| `pm set-home-activity` | 命令不存在（Amazon 裁掉了） |
| `cmd package set-home-activity` | `cmd` 这个二进制根本不存在 |
| `Settings.Secure` 写 `SET_PREFERRED_APPLICATIONS` | 权限为 `signature|trustlevel1`，第三方拿不到 |
| 装第三方 Launcher 并让系统弹选择框 | 系统不弹，`E3osLauncherActivity` 硬编码优先 |

**结论：无法替换系统桌面。只能"在系统桌面之上再盖一层自己的界面"。**

## 2. 解决方案：三层结构

```
┌─────────────────────────────────────────────┐
│ 系统 tab 栏（KINDLE / 咪咕阅读）  0–90 px    │  ← 常驻，点 KINDLE 直接跳原生图书馆
├─────────────────────────────────────────────┤
│ HomeActivity（自制桌面）                      │  ← 我们的界面，白底黑框，三个大按钮
│   微信读书 / Kindle 图书馆 / 重启微信读书      │
├─────────────────────────────────────────────┤
│ FloatService 悬浮按钮「桌面」56×38            │  ← 叠在微信读书之上，随时可回桌面
└─────────────────────────────────────────────┘
```

### 2.1 HomeActivity

- 声明 `android.intent.category.HOME`，因此它可以被 `startActivity` 当作桌面拉起，也能接收系统 HOME 意图；
- 白底黑框，避开顶部 90 px 系统 tab 栏（`setPadding(dp(26), dp(100), dp(26), dp(24))`）；
- 三个按钮：微信读书 / Kindle 图书馆 / 重启微信读书；
- 收到 `EXTRA_AUTO_WEREAD` 时，1.2 秒后自动拉起微信读书——这 1.2 秒是为了让桌面先画出来，给"连按两次返回"留一个落点。

**为什么要先画桌面再拉微信读书**：如果开机直接进微信读书，任务栈底部没有我们自己的 Activity，用户连按两次返回后会落到 Kindle 图书馆（死路）。先建桌面任务，返回才有地方可去。

### 2.2 FloatService（悬浮「桌面」按钮）

这是解决"在微信读书里怎么回桌面"的关键。

| 参数 | 值 | 说明 |
|---|---|---|
| 类型 | `TYPE_SYSTEM_ALERT` (2003) | 需要 `appops set ... SYSTEM_ALERT_WINDOW allow` |
| 尺寸 | 56 × 38 dp | 刚好容下"桌面"两个字 |
| 位置 | `x=466, y=96`（dp） | 避开 tab 栏与标题 |
| 标志 | `FLAG_NOT_FOCUSABLE \| FLAG_LAYOUT_NO_LIMITS` | 不抢焦点，可越界 |
| 生命周期 | `START_STICKY` | 被回收后系统拉起 |

#### 两个必须知道的坐标陷阱

**陷阱一：`lp.y` 从状态栏下方起算**

设置 `lp.y = 96`，实际落屏是 `y = 129`（+33 px 状态栏高度）。第一次调试时按 96 去点，永远点不到。

**陷阱二：顶部 90 px 被系统 tab 栏吃掉**

`mTouchableRegion` 显示按钮在 `(466,129)-(522,167)`，但点击无效——因为屏幕顶部 90 px 属于系统 tab 栏的触摸区，事件被它先消费。

最终把 `y` 下限锁在 `dp(64)`（落屏约 97 px），并留出底部 120 dp，避免压住微信读书的翻页栏。

#### 手势（v1.9）

| 手势 | 行为 |
|---|---|
| 短按（< 1.2 s） | 回桌面 |
| 拖动 | 移动，松手落位并写入 `SharedPreferences` |
| 长按（≥ 1.2 s 不动） | 复位到默认位置 |

拖动时做了 70 ms 节流：单核 CPU 上每次 `updateViewLayout` 都会触发一次墨水屏重绘，不节流会把主线程拖死。

### 2.3 Boot（开机广播）

```java
if (boot) {
    boolean shown = showHome(c);
    if (!shown) Starter.launch(c);      // 桌面起不来时兜底直接进阅读器
    AdbBootstrap.schedule(c);           // 独立线程，失败不影响阅读
}
```

顺序刻意保持"阅读优先"：先 `startActivity`，再把 ADB 恢复丢到后台线程。

## 3. 版本演进

| 版本 | 改动 | 结果 |
|---|---|---|
| v1.0 | 只有 `Starter`，开机直接 `am start` 微信读书 | 能自动进，但退不出来 |
| v1.2 | 加入 `AdbBootstrap` | ADB 自恢复 |
| v1.8 | 加入 `HomeActivity` + `FloatService` | 入口问题解决 |
| v1.9 | 悬浮按钮可拖动；ADB 自举日志落盘 | 当前版本 |

## 4. 实测验证（v1.8 / v1.9）

| 场景 | 结果 | 证据 |
|---|---|---|
| 桌面 → 微信读书 | ✅ | `WeRead.LauncherActivity` 窗口 22:30:11.371 |
| 桌面 → Kindle 图书馆 | ✅ | 原生图书馆正常打开 |
| 微信读书 → 悬浮按钮 → 桌面 | ✅ | `I/KindleFloat: goHome ok` |
| Kindle 图书馆 → 悬浮按钮 → 桌面 | ✅ | 原为死路，现可返回 |
| 桌面 → 重启微信读书 | ✅ | PID 1445 → 3216 |
| 拖动悬浮按钮 | ✅ | `drag end x=281 y=383` |
| 位置持久化 | ✅ | 服务重建后读回 281/383 |
| 长按复位 | ✅ | `long press -> reset to default` |

## 5. 一个没解决的问题

**顶部 90 px 的系统 tab 栏无法隐藏。** 点击 "KINDLE" 会直接跳到原生图书馆，覆盖在所有应用之上。

这意味着：即使用户在微信读书里，误触顶部也会跳到图书馆。目前只能靠"悬浮按钮回桌面"来救。

尝试过的方案：

| 方案 | 结果 |
|---|---|
| `settings put global policy_control immersive.navigation=*` | 对本机 tab 栏无效（它是 systemui 的自定义视图，不是标准 SystemUI 导航栏） |
| 反编译 systemui 改布局 | 需要改系统分区，违反"不刷机"原则 |
| 用全屏悬浮窗盖住 | tab 栏在更高层，盖不住 |

接受它，并在桌面提示用户"连按两次返回可回本页"。

## 6. 代码位置

```
launcher/source/com/kindleboot/launcher/
├── Boot.java           # BOOT_COMPLETED 接收器
├── HomeActivity.java   # 自制桌面
├── FloatService.java   # 悬浮按钮（可拖动）
├── AdbBootstrap.java   # ADB 自恢复
├── Starter.java        # 直接拉起微信读书（兜底）
└── BootLog.java        # 双写日志（logcat + 私有外部目录）
```

构建见 `launcher/README.md`。
