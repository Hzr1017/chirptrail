#!/bin/bash
# 虫鸣鸟迹 —— 一键编译并部署到 Tomcat（ROOT 应用，访问 http://localhost:8080/）
set -e
JAVA_HOME_DIR="E:/tools/jdk-17.0.21.1+2"
TOMCAT="E:/tools/apache-tomcat-9.0.125"
SRV="E:/chirptrail/server"
LIBS="E:/tools/libs"
APP="$TOMCAT/webapps/ROOT"

echo "[1/5] 编译后端 ..."
cd "$SRV"
rm -rf target/classes
mkdir -p target/classes
"$JAVA_HOME_DIR/bin/javac.exe" -encoding UTF-8 -nowarn -d target/classes \
  -cp "$TOMCAT/lib/servlet-api.jar;$LIBS/*" $(find src/main/java -name "*.java")
echo "      classes: $(find target/classes -name '*.class' | wc -l)"

echo "[2/5] 重建 webapps/ROOT ..."
rm -rf "$APP"
mkdir -p "$APP/WEB-INF/classes" "$APP/WEB-INF/lib"
cp -r target/classes/. "$APP/WEB-INF/classes/"
cp -r src/main/resources/. "$APP/WEB-INF/classes/"
cp src/main/webapp/WEB-INF/web.xml "$APP/WEB-INF/web.xml"

echo "[3/5] 拷贝依赖 jar ..."
for j in mysql-connector-j-8.4.0.jar gson-2.11.0.jar jbcrypt-0.4.jar onnxruntime-1.18.0.jar; do
  cp "$LIBS/$j" "$APP/WEB-INF/lib/"
done

echo "[4/5] 拷贝前端静态资源（如已构建） ..."
if [ -d "E:/chirptrail/web/dist" ]; then
  cp -r E:/chirptrail/web/dist/. "$APP/" 2>/dev/null || true
fi
if [ -d "E:/chirptrail/mobile/dist" ]; then
  mkdir -p "$APP/m"
  cp -r E:/chirptrail/mobile/dist/. "$APP/m/" 2>/dev/null || true
fi

echo "[5/5] 部署完成 -> $APP"
