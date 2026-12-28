# -*- coding: utf-8 -*-
"""
虫鸣鸟迹 · 稳定版本地 AI 大模型与后端一键启动脚本
====================================================
适用场景：
  Ollama 0.40.24 在部分机器上出现「首次加载成功、卸载重载后 llama-server 退出码 5」的问题。
  本脚本绕过 Ollama 调度器，直接常驻运行原生 llama-server（自带 OpenAI 兼容 /v1/chat/completions 接口），
  后端通过环境变量 CHIRPTRAIL_AI_PROVIDER=openai 直连它，模型常驻内存不反复加载，问答稳定不超时。

用法（在电脑本机执行）：
  python server/tools/start_ai_direct.py
"""
import os
import shutil
import socket
import subprocess
import sys
import time
import urllib.request

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
# 路径可通过环境变量覆盖
LLAMA_SERVER_EXE = os.environ.get("LLAMA_SERVER_EXE", r"E:\Ollama\lib\ollama\llama-server.exe")
# 默认 9B（GPU 显卡加速）；如需退回 4B 纯 CPU：
#   设置 LLAMA_MODEL_FILE=...sha256-00fe7986... 且 LLAMA_NGL=0
MODEL_FILE = os.environ.get("LLAMA_MODEL_FILE", r"E:\ollama-models\blobs\sha256-8012eef046b37c7811cc9bf1f699d8c46e80280e2c22e5c80a17b61c9ac8aad7")
LLAMA_NGL = os.environ.get("LLAMA_NGL", "99")
LLAMA_CTX = os.environ.get("LLAMA_CTX", "8192")
MODEL_ALIAS = os.environ.get("CHIRPTRAIL_AI_MODEL", "chirptrail-qwen")
AI_PORT = int(os.environ.get("AI_SERVER_PORT", "18080"))
LLAMA_LIB_DIR = os.path.dirname(os.path.abspath(LLAMA_SERVER_EXE))

TOMCAT_HOME = os.environ.get("CATALINA_HOME", r"E:\tools\apache-tomcat-9.0.125")
JAVA_HOME = os.environ.get("JAVA_HOME", r"E:\tools\jdk-17.0.21.1+2")


def clean_env():
    env = dict(os.environ)
    for k in list(env.keys()):
        ku = k.upper()
        if ku in ("NODE_OPTIONS", "ELECTRON_RUN_AS_NODE", "NODE_EXTRA_CA_CERTS", "PYTHONPATH", "CLASSPATH",
                  "HTTP_PROXY", "HTTPS_PROXY", "ALL_PROXY", "http_proxy", "https_proxy", "all_proxy"):
            env.pop(k, None)
        elif ku.startswith(("CODEBUDDY_", "WORKBUDDY_")):
            env.pop(k, None)
    return env


def port_open(port):
    with socket.socket() as s:
        s.settimeout(1)
        return s.connect_ex(("127.0.0.1", port)) == 0


def main():
    os.makedirs("E:/temp", exist_ok=True)
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    flags = subprocess.DETACHED_PROCESS | subprocess.CREATE_NEW_PROCESS_GROUP

    # 1. 启动独立 llama-server（默认 -ngl 99 GPU 显卡加速常驻；LLAMA_NGL=0 时为纯 CPU）
    if not port_open(AI_PORT):
        use_gpu = LLAMA_NGL.strip() != "0"
        if use_gpu:
            # llama-server 只在主目录找 ggml-cuda.dll，而它在 cuda_v12 子目录，建硬链接解决（不占额外磁盘）
            cuda_link = os.path.join(LLAMA_LIB_DIR, "ggml-cuda.dll")
            cuda_src = os.path.join(LLAMA_LIB_DIR, "cuda_v12", "ggml-cuda.dll")
            if not os.path.exists(cuda_link) and os.path.exists(cuda_src):
                try:
                    os.link(cuda_src, cuda_link)
                except OSError:
                    pass
        path_val = r"C:\Windows\System32;" + LLAMA_LIB_DIR
        if use_gpu:
            path_val += ";" + os.path.join(LLAMA_LIB_DIR, "cuda_v12")
        lib_env = {
            "PATH": path_val,
            "SystemRoot": r"C:\Windows",
            "TEMP": r"E:\temp",
            "TMP": r"E:\temp",
        }
        logf = open("E:/temp/llama_direct_server.log", "ab")
        cmd = [
            LLAMA_SERVER_EXE, "--model", MODEL_FILE, "--alias", MODEL_ALIAS,
            "--port", str(AI_PORT), "--host", "127.0.0.1",
            "-ngl", LLAMA_NGL, "-c", LLAMA_CTX, "-t", "8", "-np", "2",
            "--no-webui", "--offline",
        ]
        p = subprocess.Popen(cmd, cwd=LLAMA_LIB_DIR, env=lib_env, stdin=subprocess.DEVNULL,
                             stdout=logf, stderr=logf, creationflags=flags)
        print(f"已启动独立 llama-server (PID {p.pid})，等待模型就绪...", flush=True)
        for _ in range(60):
            try:
                r = opener.open(f"http://127.0.0.1:{AI_PORT}/health", timeout=2).read().decode()
                if "ok" in r:
                    print("AI 推理服务就绪。", flush=True)
                    break
            except Exception:
                pass
            time.sleep(0.5)
    else:
        print(f"AI 推理服务端口 {AI_PORT} 已在监听，跳过启动。", flush=True)

    # 2. 启动 Tomcat（带 OpenAI 直连环境变量）
    if not port_open(8080):
        env = clean_env()
        env["PATH"] = JAVA_HOME + r"\bin;C:\Windows\system32;C:\Windows;" + TOMCAT_HOME + r"\bin"
        env["JAVA_HOME"] = JAVA_HOME
        env["JRE_HOME"] = JAVA_HOME
        env["CATALINA_HOME"] = TOMCAT_HOME
        env["CATALINA_BASE"] = TOMCAT_HOME
        env["CHIRPTRAIL_DB_USER"] = os.environ.get("CHIRPTRAIL_DB_USER", "root")
        env["CHIRPTRAIL_AI_PROVIDER"] = "openai"
        env["CHIRPTRAIL_AI_BASE_URL"] = f"http://127.0.0.1:{AI_PORT}"
        env["CHIRPTRAIL_AI_MODEL"] = MODEL_ALIAS
        out = open(TOMCAT_HOME + r"\logs\catalina_manual.out", "wb")
        subprocess.Popen(["cmd.exe", "/c", TOMCAT_HOME + r"\bin\catalina.bat", "run"],
                         cwd=TOMCAT_HOME + r"\bin", stdin=subprocess.DEVNULL, stdout=out, stderr=out,
                         env=env, creationflags=flags)
        print("正在启动 Tomcat...", flush=True)
        for _ in range(60):
            if port_open(8080):
                try:
                    if opener.open("http://127.0.0.1:8080/api/public/config", timeout=3).status == 200:
                        print("Tomcat 后端就绪：http://127.0.0.1:8080", flush=True)
                        break
                except Exception:
                    pass
            time.sleep(1)
    else:
        print("Tomcat 8080 已在运行，跳过启动。若刚改过 AI 配置请重启 Tomcat 使环境变量生效。", flush=True)

    # 3. 若需手机数据线直连，配置 adb reverse（可选）
    adb = shutil.which("adb")
    if not adb:
        for cand in (
            r"E:\android-sdk\platform-tools\adb.exe",
            os.path.expandvars(r"%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"),
        ):
            if os.path.isfile(cand):
                adb = cand
                break
    if adb:
        try:
            r = subprocess.run([adb, "reverse", "tcp:8080", "tcp:8080"], timeout=10, capture_output=True)
            if r.returncode == 0:
                print("已配置手机 USB 直连端口转发：adb reverse tcp:8080 tcp:8080", flush=True)
        except Exception:
            pass


if __name__ == "__main__":
    main()
