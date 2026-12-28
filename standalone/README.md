# 虫鸣鸟迹 · 安卓单机版（端侧 AI）

本目录是「安卓单机版」的工程与工具：APK 内自带离线 H5、IndexedDB 数据与 ONNX 识物模型，
大模型（Qwen3.5-4B Q4_K_M，GGUF）由用户导入手机后在端侧用 llama.cpp 运行，不需要电脑后端。

## 目录

- `android/`：Gradle 工程（`com.chirptrail.lite`）
  - `app/src/main/java/com/chirptrail/lite/`：`MainActivity`（WebView 壳 + 资源拦截 + 文件选择）、`CtNative`（JS 桥：classify/chat/modelStatus/openModelManager）、`OnnxClassifier`（ONNX Runtime Mobile 识物）、`LlamaBridge` + `CtNative` 加载逻辑、`ModelPanel`（原生模型管理面板）
  - `app/src/main/cpp/`：`ct_engine.cpp`（llama.cpp 推理核心，ChatML 预填空 think 块的非思考模式）、`llama_jni.cpp`（JNI 封装）、`llama/`（llama.cpp 源码，含 `qwen35` 架构支持）、`host/`（宿主机验证程序）
  - `app/src/main/assets/www/`：单机版 H5 构建产物（`VITE_LOCAL=1`，`localAdapter` 接管全部接口）
  - `app/src/main/assets/models/`：`mobilenetv2.onnx` + `imagenet_classes.txt`
  - `app/src/main/assets/seed/`：种子数据（13 个 JSON + uploads 图片）
  - `tools/push_model.bat`：adb 推送 GGUF 到手机
- `tools/`：H5 单机版测试脚本 `test_h5.py`、`dev_server.py`、`export_seed.py`、已保存的端侧验证输出 `host_test_output.txt`
- `使用说明-安卓单机版.txt`：交付给使用者的说明

## 构建 APK（命令行，全部在 E 盘）

```bash
export TEMP=E:/temp TMP=E:/temp JAVA_HOME=E:/tools/jdk-17.0.21.1+2 GRADLE_USER_HOME=E:/gradle-home
cd E:/chirptrail/standalone/android
E:/tools/gradle-8.7/bin/gradle assembleDebug --console=plain -x lint
# 产物：app/build/outputs/apk/debug/app-debug.apk（约 63 MB，arm64-v8a，minSdk 24）
```

构建注意：C 盘空间极紧张，务必让 `TEMP/TMP` 指向 `E:/temp`；签名使用工程内 `keystore/chirptrail.jks`（避免写入 `~/.android/debug.keystore`）。

## 宿主机验证端侧推理核心（可选）

`app/src/main/cpp/host/host_test.cpp` 与手机端使用同一份 `ct_engine.cpp` 和 llama.cpp 源码，
在 Windows x86_64 上用 Zig 编译成 `E:/temp/hostx/host_llama_test.exe`（见 `host/make_host_ninja.py` 的说明），
用真实 GGUF 跑 4 个业务场景（观测问答、多轮对话、描述润色、物种科普），结果见 `tools/host_test_output.txt`：

```
=== [chat_guide]     ok=1 genTok=73  10.87 tok/s eog=1
=== [chat_multiturn] ok=1 genTok=47  10.75 tok/s eog=1
=== [polish]         ok=1 genTok=33  11.13 tok/s eog=1
=== [species_intro]  ok=1 genTok=95  11.58 tok/s eog=1
=== [empty]          ok=0 err=empty-messages
SUMMARY: 4 cases, failed=0
```

## 模型文件

- 本地：`E:\开发工具\04_AI运行时与模型\llm\Qwen3.5-4B-Q4_K_M.gguf`（约 2.6 GB）
- 手机端路径：`/sdcard/Android/data/com.chirptrail.lite/files/models/`，也可在 App 内用系统文件选择器导入
- 运行时自动适配：≥10GB 内存 → n_ctx 8192；≥5GB → 4096；否则 2048；8 核及以上 6 线程
