#!/bin/bash
# 构建安卓客户端 APK（不依赖 Gradle / Android Studio，仅用 Android SDK build-tools）
# 环境要求：E:/android-sdk 下已安装 build-tools;34.0.0 与 platforms;android-34（sdkmanager 安装）
set -e
SDK="E:/android-sdk"
BT="$SDK/build-tools/34.0.0"
AJ="$SDK/platforms/android-34/android.jar"
JDK="E:/tools/jdk-17.0.21.1+2"
PY="D:/python3.12/python.exe"
cd "$(dirname "$0")"
WDW=$(cygpath -w "$PWD")
BTW=$(cygpath -w "$BT")
AJW=$(cygpath -w "$AJ")

rm -rf build out
mkdir -p build/gen build/classes build/dex build/unaligned out

echo "[1/6] aapt2 编译与链接资源 ..."
"$BT/aapt2.exe" compile --dir res -o build/res.zip
"$BT/aapt2.exe" link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml \
  -R build/res.zip --java build/gen \
  --min-sdk-version 24 --target-sdk-version 34 --version-code 1 --version-name 1.0.0 --auto-add-overlay

echo "[2/6] javac 编译 Activity ..."
"$JDK/bin/javac.exe" -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$AJ" \
  -d build/classes src/com/chirptrail/app/MainActivity.java build/gen/com/chirptrail/app/R.java
"$JDK/bin/jar.exe" cf build/app_classes.jar -C build/classes .

echo "[3/6] d8 生成 classes.dex ..."
export JAVA_HOME="$JDK"
export PATH="/e/tools/jdk-17.0.21.1+2/bin:$PATH"
cmd //c "$BTW\\d8.bat --release --lib $AJW --min-api 24 --output $WDW\\build\\dex $WDW\\build\\app_classes.jar"

echo "[4/6] 合并 dex、zipalign 对齐 ..."
"$PY" - <<'EOF'
import zipfile, shutil
shutil.copyfile("build/base.apk", "build/unaligned/unaligned.apk")
with zipfile.ZipFile("build/unaligned/unaligned.apk", "a", zipfile.ZIP_DEFLATED) as z:
    z.write("build/dex/classes.dex", "classes.dex")
print("  entries:", zipfile.ZipFile("build/unaligned/unaligned.apk").namelist())
EOF
"$BT/zipalign.exe" -f -p 4 build/unaligned/unaligned.apk build/aligned.apk

echo "[5/6] 生成调试签名并签名 ..."
if [ ! -f debug.keystore ]; then
  "$JDK/bin/keytool.exe" -genkeypair -keystore debug.keystore -alias androiddebugkey \
    -storepass android -keypass android -dname "CN=ChirpTrail,O=CourseDesign,C=CN" \
    -keyalg RSA -keysize 2048 -validity 10000
fi
OUT="out/chirptrail-android-v1.0.0.apk"
cmd //c "$BTW\\apksigner.bat sign --ks $WDW\\debug.keystore --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out $WDW\\out\\chirptrail-android-v1.0.0.apk $WDW\\build\\aligned.apk"

echo "[6/6] 校验 ..."
cmd //c "$BTW\\apksigner.bat verify --print-certs $WDW\\out\\chirptrail-android-v1.0.0.apk" | head -6
"$BT/aapt2.exe" dump badging "$OUT" | grep -E "^package|sdkVersion|targetSdk|application-label:|launchable-activity" | head -6
ls -la "$OUT"
