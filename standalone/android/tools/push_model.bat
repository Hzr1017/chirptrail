@echo off
chcp 65001 >nul
setlocal
rem ============================================================
rem  虫鸣鸟迹·单机版：把 Qwen3.5-4B 端侧大模型推送到安卓手机
rem  前置条件：手机已开启「开发者选项 → USB 调试」，数据线连接电脑并允许调试
rem  用法：双击本脚本；或  push_model.bat "D:\其他路径\xxx.gguf"
rem ============================================================
set "ADB=E:\android-sdk\platform-tools\adb.exe"
set "PKG=com.chirptrail.lite"
set "GGUF=%~1"
if "%GGUF%"=="" set "GGUF=E:\开发工具\04_AI运行时与模型\llm\Qwen3.5-4B-Q4_K_M.gguf"

if not exist "%ADB%" (
  echo [错误] 找不到 adb：%ADB%
  pause & exit /b 1
)
if not exist "%GGUF%" (
  echo [错误] 找不到模型文件：%GGUF%
  echo 请把 Qwen3.5-4B-Q4_K_M.gguf 放到上述位置，或把路径作为参数传给本脚本。
  pause & exit /b 1
)

echo [1/4] 检查已连接的手机...
"%ADB%" devices
echo.
echo [2/4] 创建应用模型目录 /sdcard/Android/data/%PKG%/files/models ...
"%ADB%" shell mkdir -p /sdcard/Android/data/%PKG%/files/models
echo [3/4] 正在推送模型（约 2.6 GB，USB 3.0 约需 20~60 秒）...
"%ADB%" push "%GGUF%" /sdcard/Android/data/%PKG%/files/models/
if errorlevel 1 (
  echo.
  echo [失败] 推送失败。常见原因：
  echo   - 手机未授权 USB 调试（请在手机弹窗中点“允许”）
  echo   - 部分系统限制 adb 写 Android/data：可改为把模型拷到手机 Download 目录，
  echo     再在 App 的「端侧模型」面板里点“导入 GGUF 模型”用文件选择器选中它。
  pause & exit /b 1
)
echo [4/4] 完成！打开「虫鸣鸟迹」App，在「我的 → 端侧模型」中可看到模型已安装并自动加载。
pause
