#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""构建 WeRead Starter APK：javac -> d8 -> aapt2 -> 打包 dex -> zipalign -> apksigner。

用法示例：
    export KS_PASS='your-store-password'
    python build_launcher_apk.py \
        --src ../../launcher/source --out ../../launcher/weread-starter.apk \
        --android-jar $ANDROID_HOME/platforms/android-34/android.jar \
        --build-tools $ANDROID_HOME/build-tools/34.0.0 \
        --jdk "$JAVA_HOME" \
        --keystore ./my-release.p12 --alias mykey --storepass-env KS_PASS

设计说明：
- 不硬编码任何路径、密码、序列号；
- 密码只从环境变量读取，不接受命令行明文；
- 所有中间产物落在 --work 指定的临时目录，构建完可删。
"""
import argparse
import os
import shutil
import subprocess
import sys
import zipfile


def run(cmd, env=None, check=True):
    shown = list(cmd)
    for i, a in enumerate(shown):
        if isinstance(a, str) and ("pass:" in a or "env:" in a):
            shown[i] = "<redacted>"
    print(">>", " ".join(shown), flush=True)
    p = subprocess.run(cmd, env=env, capture_output=True, text=True, errors="replace")
    out = (p.stdout or "") + (p.stderr or "")
    if out.strip():
        print(out.strip()[:3000], flush=True)
    if check and p.returncode != 0:
        raise SystemExit("FAILED rc=%d: %s" % (p.returncode, cmd))
    return p.returncode, out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", required=True, help="源码根目录（含 AndroidManifest.xml）")
    ap.add_argument("--out", required=True, help="输出 APK 路径")
    ap.add_argument("--android-jar", required=True)
    ap.add_argument("--build-tools", required=True)
    ap.add_argument("--jdk", required=True)
    ap.add_argument("--keystore", required=True)
    ap.add_argument("--alias", required=True)
    ap.add_argument("--storepass-env", default="KS_PASS",
                    help="存放 keystore 密码的环境变量名")
    ap.add_argument("--work", default="build")
    args = ap.parse_args()

    bt = args.build_tools
    javac = os.path.join(args.jdk, "bin", "javac.exe" if os.name == "nt" else "javac")
    d8 = os.path.join(bt, "d8.bat" if os.name == "nt" else "d8")
    aapt2 = os.path.join(bt, "aapt2.exe" if os.name == "nt" else "aapt2")
    zipalign = os.path.join(bt, "zipalign.exe" if os.name == "nt" else "zipalign")
    apksigner = os.path.join(bt, "apksigner.bat" if os.name == "nt" else "apksigner")

    ks_pass = os.environ.get(args.storepass_env)
    if not ks_pass:
        raise SystemExit("环境变量 %s 未设置（keystore 密码）" % args.storepass_env)

    env = dict(os.environ)
    env["JAVA_HOME"] = args.jdk
    env["PATH"] = os.path.join(args.jdk, "bin") + os.pathsep + env.get("PATH", "")

    work = os.path.abspath(args.work)
    if os.path.isdir(work):
        shutil.rmtree(work)
    classes = os.path.join(work, "classes")
    dexdir = os.path.join(work, "dex")
    os.makedirs(classes)
    os.makedirs(dexdir)

    srcs = []
    for root, _dirs, files in os.walk(os.path.join(args.src, "com")):
        for n in files:
            if n.endswith(".java"):
                srcs.append(os.path.join(root, n))
    if not srcs:
        raise SystemExit("没有找到 .java 源文件")
    print("sources:", len(srcs), flush=True)

    # 1) javac（JDK 17 不支持 -bootclasspath，失败则去掉重试）
    rc, _ = run([javac, "-encoding", "UTF-8", "-source", "8", "-target", "8",
                 "-bootclasspath", args.android_jar, "-classpath", args.android_jar,
                 "-d", classes] + srcs, env=env, check=False)
    if not any(f.endswith(".class") for _r, _d, fs in os.walk(classes) for f in fs):
        run([javac, "-encoding", "UTF-8", "-source", "8", "-target", "8",
             "-classpath", args.android_jar, "-d", classes] + srcs, env=env)

    cls = [os.path.join(r, f) for r, _d, fs in os.walk(classes) for f in fs
           if f.endswith(".class")]
    if not cls:
        raise SystemExit("javac 没有产出 class 文件")

    # 2) d8
    run([d8, "--lib", args.android_jar, "--min-api", "21", "--output", dexdir] + cls, env=env)
    dex = os.path.join(dexdir, "classes.dex")
    if not os.path.exists(dex):
        raise SystemExit("d8 没有产出 classes.dex")

    # 3) aapt2 link（本项目无资源，只有 manifest）
    unsigned = os.path.join(work, "unsigned.apk")
    run([aapt2, "link", "-o", unsigned, "-I", args.android_jar,
         "--manifest", os.path.join(args.src, "AndroidManifest.xml"),
         "--min-sdk-version", "21", "--target-sdk-version", "22"], env=env)

    # 4) 把 classes.dex 塞进 APK
    withdex = os.path.join(work, "withdex.apk")
    with zipfile.ZipFile(unsigned) as zin, zipfile.ZipFile(withdex, "w") as zout:
        for it in zin.infolist():
            if it.filename == "classes.dex":
                continue
            zout.writestr(it, zin.read(it.filename))
        zout.write(dex, "classes.dex")

    # 5) zipalign
    aligned = os.path.join(work, "aligned.apk")
    run([zipalign, "-f", "-p", "4", withdex, aligned], env=env)

    # 6) 签名（密码通过 env: 传递，不进入进程参数，也不进入日志）
    run([apksigner, "sign", "--ks", args.keystore,
         "--ks-pass", "env:" + args.storepass_env, "--ks-key-alias", args.alias,
         "--key-pass", "env:" + args.storepass_env, "--min-sdk-version", "21",
         "--v1-signing-enabled", "true", "--v2-signing-enabled", "true",
         "--out", args.out, aligned], env=env)

    # 7) 校验
    run([apksigner, "verify", "--min-sdk-version", "21", "--verbose", args.out], env=env)
    print("APK:", args.out, os.path.getsize(args.out), flush=True)


if __name__ == "__main__":
    sys.exit(main())
