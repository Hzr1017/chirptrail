# -*- coding: utf-8 -*-
"""
uni-app 安卓云打包脚本（规避 WorkBuddy 沙箱注入环境变量导致 HBuilderX 子进程秒退的问题）。

用法（需本机已登录 DCloud 账号并绑定手机号）：
    python uniapp/tools/cloud_pack.py

原理说明：
1. WorkBuddy 会话会向环境注入 NODE_OPTIONS=--require=.../node-language-shim.cjs 和 ELECTRON_RUN_AS_NODE=1，
   HBuilderX 派生编译 node 子进程继承后会 33ms 内退出；因此这里用注册表读取的干净系统 PATH + 剔除注入变量重建环境。
2. 每次重启全新的 HBuilderX，并把它自身的 stdin/stdout/stderr 重定向到文件/空设备，
   避免其父 Python 进程退出后句柄失效导致后续打包的 node 子进程秒退。
3. 调用 cli.exe pack 提交 Android 云端证书打包（androidpacktype=3）。
4. 打包成功后自动消耗 1 次临时下载次数，把 APK 下载到 unpackage/release/apk/ 长期保存。
"""
import os
import re
import subprocess
import sys
import time
import urllib.request
import winreg

HBX_DIR = r"E:\tools\HBuilderX"
PROJECT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
PKG_NAME = "com.chirptrail.uniapp"


def read_reg_path(root, sub):
    try:
        with winreg.OpenKey(root, sub, 0, winreg.KEY_READ) as k:
            v, _ = winreg.QueryValueEx(k, "Path")
            return os.path.expandvars(v)
    except OSError:
        return ""


def make_clean_env():
    path = (read_reg_path(winreg.HKEY_LOCAL_MACHINE,
            r"SYSTEM\CurrentControlSet\Control\Session Manager\Environment") + ";" +
            read_reg_path(winreg.HKEY_CURRENT_USER, r"Environment") +
            r";C:\Windows\System32;C:\Windows")
    env = {k: v for k, v in os.environ.items() if k.upper() not in
           ("NODE_OPTIONS", "ELECTRON_RUN_AS_NODE", "NODE_EXTRA_CA_CERTS",
            "NODE_SKIP_PLATFORM_CHECK", "PATH")}
    env["PATH"] = path
    env["TEMP"] = r"E:\temp"
    env["TMP"] = r"E:\temp"
    return env


def main():
    env = make_clean_env()
    # 关闭旧 HBuilderX 并干净重启
    subprocess.run(["taskkill", "/F", "/IM", "HBuilderX.exe"], capture_output=True, env=env)
    time.sleep(3)
    os.makedirs(r"E:\temp", exist_ok=True)
    hlog = open(r"E:\temp\hbuilderx-stdout.log", "ab")
    devnull = open(os.devnull, "rb")
    subprocess.Popen([os.path.join(HBX_DIR, "HBuilderX.exe")], cwd=HBX_DIR, env=env,
                     stdin=devnull, stdout=hlog, stderr=hlog, close_fds=True)
    time.sleep(14)
    subprocess.run([os.path.join(HBX_DIR, "cli.exe"), "project", "open", "--path", PROJECT],
                   cwd=HBX_DIR, env=env, capture_output=True, timeout=60)

    cmd = [os.path.join(HBX_DIR, "cli.exe"), "pack", "--project", PROJECT,
           "--platform", "android", "--android.packagename", PKG_NAME,
           "--android.androidpacktype", "3", "--ignoreWarnings", "true",
           "--splashads", "false", "--rpads", "false", "--unimpads", "false"]
    p = subprocess.Popen(cmd, cwd=HBX_DIR, env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    lines = []
    for raw in iter(p.stdout.readline, b""):
        s = raw.decode("utf-8", "replace")
        lines.append(s)
        print(s.rstrip(), flush=True)
    p.wait()
    text = "".join(lines)
    m = re.search(r"下载地址:\s*(https?://\S+)", text)
    if not m:
        print("云打包未返回下载地址，请检查上方日志。", file=sys.stderr)
        return 1
    url = m.group(1)
    dst_dir = os.path.join(PROJECT, "unpackage", "release", "apk")
    os.makedirs(dst_dir, exist_ok=True)
    dst = os.path.join(dst_dir, "虫鸣鸟迹-uni-app版-v1.0.0.apk")
    print("开始下载 APK ->", dst, flush=True)
    urllib.request.urlretrieve(url, dst)
    print("下载完成:", dst, "%.2f MB" % (os.path.getsize(dst) / 1048576))
    return 0


if __name__ == "__main__":
    sys.exit(main())
