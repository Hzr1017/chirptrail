#!/bin/bash
# 构建 Windows 桌面启动器（JDK 17 自带 jpackage，无需安装 WiX）
set -e
JDK="E:/tools/jdk-17.0.21.1+2"
cd "$(dirname "$0")"

rm -rf build/classes build/launcher.jar build/input dist
mkdir -p build/classes build/input dist/out

echo "[1/4] 编译 Launcher.java ..."
"$JDK/bin/javac.exe" -encoding UTF-8 -Xlint:none -d build/classes src/Launcher.java
"$JDK/bin/jar.exe" cfe build/launcher.jar Launcher -C build/classes .
cp build/launcher.jar build/input/

echo "[2/4] jpackage 生成应用镜像 ..."
"$JDK/bin/jpackage.exe" --type app-image --name "虫鸣鸟迹" \
  --input build/input --main-jar launcher.jar --main-class Launcher \
  --dest dist/out --icon assets/app.ico \
  --add-modules java.desktop,java.logging --java-options "-Dfile.encoding=UTF-8"

echo "[3/4] 附带 SQL、默认配置与说明 ..."
APP="dist/out/虫鸣鸟迹"
mkdir -p "$APP/sql"
cp ../sql/schema.sql ../sql/data.sql ../sql/patch_images.sql "$APP/sql/"
cp launcher.properties "$APP/launcher.properties"
cp 使用说明.txt "$APP/使用说明.txt"

echo "[4/4] 完成：$APP"
du -sh "$APP"
