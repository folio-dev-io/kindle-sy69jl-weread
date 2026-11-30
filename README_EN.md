# Turning a Kindle SY69JL (Migu) into a WeRead E-Ink Reader

A field report and working toolchain for converting a 2017 **Kindle SY69JL "Migu" edition** (`KFBJWI` / `eanab`, Freescale **i.MX6SL**, Fire OS 5.7.2.8 / Android 5.1.1) into a single-purpose **WeRead (WeChat Reading) e-ink reader** that boots straight into the app, supports touch page turns, and can still be serviced over USB ADB.

No custom ROM. No bootloader unlock. No `fuse` writes. The stock Amazon Fire OS and its E-Ink display stack are left intact. Only three things are added:

1. an Android console over **UART** (uid 0, but inside the `shell` SELinux domain — a restricted root);
2. WeRead installed through `pm` **streaming install from stdin**;
3. a tiny launcher that starts WeRead at boot and re-enables **USB ADB** on the way.

> Every claim below is backed by on-device evidence. **Grade A** = direct log / command output / datasheet support. **Grade B** = a model that explains the observation but has not been exclusively verified.

![System tabs and the floating entry button](examples/sanitized-screenshots/01-system-tabs-and-entry-button.png)

---

## Result at a glance

| Item | Result | Evidence |
|---|---|---|
| Device | Kindle SY69JL Migu (`KFBJWI` / `eanab`) | A |
| SoC | i.MX6SL rev1.3, Cortex-A9 **single core @ 792 MHz**, no 3D GPU | A (U-Boot banner) |
| RAM | 512 MiB physical, ~498 MB visible to Android | A |
| Display | 600×800 e-ink panel with capacitive touch | A |
| OS | Fire OS 5.7.2.8 / Android 5.1.1 (API 22), armeabi-v7a | A |
| Boot chain | HAB secure boot enabled, bootloader locked | A |
| Command channel | UART `ttymxc0` @ 115200 plus a self-built two-way TCP bridge | A |
| WeRead | **1.0.0 installed** (27,479,161 B, 116.76 s). Login, shelf, reading, page turns all work | A |
| Newer WeRead | 1.9.9+ rejected by `minSdk 23` (A); 1.9.3 / 1.9.5 fail with `INSTALL_FAILED_DEXOPT` (A), attributed to dex2oat memory pressure (B) | A / B |
| Auto-start | **Done** — BOOT_COMPLETED → launcher → WeRead, verified over multiple cold boots | A |
| App entry point | **Done** — custom home screen plus a draggable floating "桌面" button | A |
| USB ADB | **Done** — restored automatically at boot, 4/4 cold boots, ~3.1 s | A |
| Refresh modes | Partial: log shows `waveform:257 / updatemode:0`, measured **100–250 ms**. Full: `waveform:2 / updatemode:1`, measured **500–700 ms**. These are **AndE request values, not the waveform the EPDC driver finally selected** (see [docs/11](docs/11-ande-waveform.md)) | timing A / semantics B |
| Ghosting | **Partial** — no automatic "full refresh every N pages" exists; three manual clearing methods documented. **Automatic periodic clearing is not implemented** | A |
| Power-on | Hold power ~10 s; roughly 100–110 s from press to usable | A |
| Known limits | WeRead pinned to 1.0.0; default launcher cannot be changed; TCP ADB cannot self-start | A |

---

## What it feels like

![Home screen](examples/sanitized-screenshots/02-launcher-home.png)

- **Boot**: hold power for 10 seconds, wait ~100 seconds, land directly on the WeRead shelf. No interaction required.
- **Exit**: press Back twice inside WeRead to reach the home screen, or tap the floating "桌面" button in the top-right corner from any screen.
- **Home screen**: three large targets — WeRead / Kindle Library / Restart WeRead.
- **Service**: plug in USB, wait ~100 seconds, ADB is available with no on-device action.

---

## How it works

Four self-written components, all in user space:

```
BOOT_COMPLETED
   │
   ├─► Boot (BroadcastReceiver)
   │      ├─► HomeActivity (custom home, carries an auto_weread flag)
   │      │      └─ 1.2 s later: am start WeRead
   │      └─► AdbBootstrap (separate thread)
   │             └─ ContentResolver.update(adb_enabled = 1)
   │                   └─ SettingsProvider notify → UsbDeviceManager
   │                         └─ sys.usb.config = mtp,adb → adbd starts
   │
   └─► HomeActivity.onPause → FloatService (TYPE_SYSTEM_ALERT overlay button)
```

The subtle part is **ADB**: it is not a toggle you can simply leave on. Amazon's `init.fosflags.sh` runs at every boot, sees `ro.build.tags=release-keys`, and strips ADB again. The only reliable fix is to generate a real settings change notification for `adb_enabled` after `BOOT_COMPLETED`. Details in [docs/06-adb-persistence.md](docs/06-adb-persistence.md).

---

## Requirements and risks

- **You must open the device and solder to UART.** Without it there is no first command channel and nothing else in this repo can be applied. Read [docs/02-hardware-disassembly.md](docs/02-hardware-disassembly.md) and [docs/14-recovery-and-rollback.md](docs/14-recovery-and-rollback.md) first.
- **UART is a diagnostic channel, not a recovery channel.** It gives you boot logs and, once Android is up, a console. It does **not** guarantee access to a U-Boot prompt (autoboot is enabled and the bootloader is locked), and it cannot repair a corrupted partition. If you flash something bad, UART can tell you where it died — it cannot bring the device back.
- **HAB secure boot is on.** A bad flash is unrecoverable. This project therefore never writes to any partition.
- **Privilege reality:** the UART console runs as **uid 0 but inside the `shell` SELinux domain**; the USB ADB shell runs as **uid 2000**. There is no `su`, no Magisk, no permissive mode and no unrestricted `adb root`. See [docs/05 · 1.1](docs/05-android-environment.md).
- The launcher is built against API 22 and signed with your own key. Keep that keystore: losing it means uninstall/reinstall and a new app UID.

---

## Deployment

Two stages. **Do not skip stage A** — the device has no ADB until the launcher is installed and has booted once.

### Stage A — first install (there is no ADB yet)

> The first time you do this, **ADB does not exist on the device**. It is turned on by the launcher itself, at boot. Every step below therefore goes over **UART + the TCP bridge**, never `adb install`.

1. **Solder UART** — three wires (TX / RX / GND), USB-TTL at `115200 8N1`. See [docs/03-uart-connection.md](docs/03-uart-connection.md).
2. **Bring up the command channel** — `scripts/host/tcp_cmd_server.py` on the PC plus `busybox nc` on the device gives you command-down / log-up. See [docs/04-uart-and-tcp-tools.md](docs/04-uart-and-tcp-tools.md).
3. **Stream-install WeRead 1.0.0** — `pm install-create` / `install-write` reading the APK from stdin, so nothing lands on the filesystem. Script: `scripts/install/install_apk_streaming.sh`. **1.0.0 only** — see [docs/08](docs/08-dexopt-troubleshooting.md).
4. **Stream-install the launcher, then grant permissions** — build it with `scripts/host/build_launcher_apk.py` (JDK 17 + Android build-tools). Then, **on the UART console**:
   ```sh
   pm grant com.kindleboot.launcher android.permission.WRITE_SECURE_SETTINGS
   appops set com.kindleboot.launcher SYSTEM_ALERT_WINDOW allow
   ```
   Skipping the first one means ADB will never come back after boot. Skipping the second means the floating button throws `BadTokenException`.
5. **Cold-boot verification** — hold power to shut down, hold ~10 s to boot, wait ~100 s. You should see: home screen → WeRead auto-launches → floating button present → USB ADB comes back on its own. Criteria in [docs/13-usb-maintenance.md](docs/13-usb-maintenance.md).

### Stage B — day-to-day service (ADB available)

Once stage A step 5 passes, plug in USB, wait ~100 s, and `adb devices` will list the device. From then on everything is done over USB:

```bash
adb devices
adb install -r weread-starter.apk          # upgrade in place (same keystore required)
adb uninstall com.kindleboot.launcher      # remove
adb shell pm grant com.kindleboot.launcher android.permission.WRITE_SECURE_SETTINGS
adb shell "input keyevent 26; sleep 2; input keyevent 224"   # one-shot screen clear
```

Rollback and self-rescue: [docs/14-recovery-and-rollback.md](docs/14-recovery-and-rollback.md).

> Order matters: **UART → TCP → install app → install launcher → grant → cold boot → ADB appears → only then use USB.**

---

## Repository layout

```
kindle-sy69jl-weread/
├── README.md / README_EN.md
├── docs/                     # 18 documents, ordered like the actual build
├── launcher/                 # Java launcher source, no third-party deps
├── scripts/
│   ├── host/                 # PC side: TCP command server, log receiver, APK build
│   ├── device/               # device side: streaming install, property probes
│   ├── diagnostics/          # boot timing analysis, screenshot sanitizing
│   ├── install/              # install flow
│   └── maintenance/          # screen clear, ADB health check
├── examples/
│   ├── redacted-logs/
│   └── sanitized-screenshots/
└── third-party/REFERENCES.md
```

Start with [docs/00-project-overview.md](docs/00-project-overview.md), then read in numeric order. [docs/15-project-history.md](docs/15-project-history.md) records every wrong turn, including three conclusions that were later disproved — worth reading before you trust any blog post about this device.

---

## Hard-won facts worth knowing

- **68 seconds of black screen at boot is normal.** `WindowManager: BOOT TIMEOUT: forcing display enabled` fires 68–69 s after kernel start, consistently across five boots. It is firmware behaviour, not a hang.
- **A short power press does not boot this device from cold.** Hold ~10 s. Holding 20 s does a hard cut that leaves the panel fully black.
- **`adb_enabled` reads 0 at every boot** even though it was 1 before shutdown. Four cold boots confirm it.
- **A "false 0252" appears for ~1.4 s early in boot** because `init` briefly applies the leftover `persist.sys.usb.config`; it is not a working adbd. Judge ADB readiness by a stable PID or `adb devices`.
- **WeRead's page turns always log `waveform:257 / updatemode:0`** — six consecutive turns produced zero full refreshes. That is an AndE *request* value, not evidence of which waveform the driver actually ran (see [docs/11](docs/11-ande-waveform.md)). Ghosting is structural, not a bug you can configure away.

---

## Known limitations

Read this before you buy hardware for this project.

| Limitation | Type | Detail |
|---|---|---|
| **WeRead pinned to 1.0.0** | hard | 1.9.9+ requires `minSdk` 23 (device is API 22). 1.9.3 / 1.9.5 fail with `INSTALL_FAILED_DEXOPT`; the cause is *believed* to be dex2oat memory pressure but was never confirmed (no lowmemorykiller log). See [docs/08](docs/08-dexopt-troubleshooting.md). |
| **No automatic periodic refresh** | not implemented | The system has no "full refresh every N pages" behaviour, and a third-party app cannot observe page-turn events. Only manual clearing (sleep/wake is fastest). See [docs/12](docs/12-ghosting-optimization.md). |
| **Default launcher cannot be replaced** | hard | No `pm set-home-activity`, no `cmd`, and `SET_PREFERRED_APPLICATIONS` is `signature|trustlevel1`. |
| **90 px system tab bar cannot be hidden** | hard | Lives in systemui above all apps; tapping KINDLE jumps to the stock library. |
| **~68 s black screen at boot** | firmware | `WindowManager: BOOT TIMEOUT: forcing display enabled`, 68–69 s across five boots. Not a hang. |
| **Must hold power ~10 s from cold** | hardware | A short press does not start the PMIC. |
| **No EPDC-level waveform evidence** | open | Only AndE request values are observable. Driver selection and panel waveform are unknown. |
| **Verified on exactly one device** | scope | SY69JL / KFBJWI / eanab, Fire OS 5.7.2.8 only. Paperwhite / Oasis / KT4 have a completely different boot chain and launcher structure. |

---

## License

- Code (`launcher/`, `scripts/`): **MIT** — see [LICENSE](LICENSE)
- Documentation (`docs/`, READMEs): **CC BY 4.0** — see [docs/LICENSE-CC-BY-4.0.txt](docs/LICENSE-CC-BY-4.0.txt)
- Third-party references: [third-party/REFERENCES.md](third-party/REFERENCES.md)

Not affiliated with or endorsed by Amazon or Tencent. Kindle and Fire OS are trademarks of Amazon; WeRead is a Tencent product. No proprietary binaries are distributed here.
