#!/bin/bash
# 智创聚核 · 纯原生 Android 手工工具链构建脚本（无 Gradle / 无 WebView）
# 兼容 macOS / Linux / GitHub Actions：自动探测 SDK 与 JDK，也可通过环境变量覆盖。
set -e
ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

if [ -n "$ANDROID_HOME" ] && [ -d "$ANDROID_HOME" ]; then
  SDK="$ANDROID_HOME"
elif [ -d "$HOME/Library/Android/sdk" ]; then
  SDK="$HOME/Library/Android/sdk"
elif [ -d "$HOME/Android/Sdk" ]; then
  SDK="$HOME/Android/Sdk"
elif [ -d "/home/user/android-sdk" ]; then
  SDK="/home/user/android-sdk"
else
  echo "未找到 Android SDK，请设置 ANDROID_HOME 环境变量" >&2; exit 1
fi

BT="$SDK/build-tools/34.0.0"
if [ ! -x "$BT/aapt2" ]; then
  echo "缺少 build-tools;34.0.0，请先用 sdkmanager 安装" >&2; exit 1
fi
AJAR="$SDK/platforms/android-34/android.jar"
if [ ! -f "$AJAR" ]; then
  echo "缺少 platforms;android-34" >&2; exit 1
fi

if [ -z "$JAVA_HOME" ] && [ -d "/home/user/jdk17" ]; then
  export JAVA_HOME=/home/user/jdk17
fi
if [ -n "$JAVA_HOME" ]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
export PATH="$BT:$PATH"

mkdir -p libs
if [ ! -f libs/ecj.jar ]; then
  curl -fSL https://repo1.maven.org/maven2/org/eclipse/jdt/core/compiler/ecj/4.6.1/ecj-4.6.1.jar -o libs/ecj.jar
fi
if [ ! -f libs/d8.jar ]; then
  cp "$BT/lib/d8.jar" libs/d8.jar
fi

rm -rf build/gen build/classes build/dex build/unsigned.apk build/aligned.apk build/res.zip
mkdir -p build/gen build/classes build/dex dist

echo "[1/6] aapt2 compile & link (with assets)"
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/unsigned.apk -I "$AJAR" \
  --manifest AndroidManifest.xml --java build/gen -A assets \
  --min-sdk-version 24 --target-sdk-version 34 \
  build/res.zip

echo "[2/6] javac"
find src build/gen -name "*.java" > build/sources.txt
javac -encoding UTF-8 --release 11 -cp "$AJAR:libs/d8.jar:libs/ecj.jar" -d build/classes @build/sources.txt

echo "[3/6] d8 dex (app + ECJ compiler + D8 dexer -> multidex)"
find build/classes -name "*.class" > build/classes.txt
java -cp "libs/d8.jar" com.android.tools.r8.D8 --lib "$AJAR" --min-api 24 --output build/dex \
  @build/classes.txt libs/d8.jar libs/ecj.jar 2>&1 | tail -20

echo "[4/6] pack all dex files (STORED)"
python3 - <<'PY'
import glob, zipfile
with zipfile.ZipFile('build/unsigned.apk', 'a') as z:
    for dex in sorted(glob.glob('build/dex/classes*.dex')):
        z.write(dex, dex.split('/')[-1], compress_type=zipfile.ZIP_STORED)
        print('packed', dex)
PY

echo "[5/6] zipalign"
$BT/zipalign -f -p 4 build/unsigned.apk build/aligned.apk

if [ ! -f build/aicouncil.jks ]; then
  keytool -genkeypair -v -keystore build/aicouncil.jks -alias aicouncil \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass aicouncil123 -keypass aicouncil123 \
    -dname "CN=ZhiChuangJuHe, OU=Apps, O=AICouncil, L=Beijing, C=CN" >/dev/null 2>&1
fi

echo "[6/6] apksigner"
OUT="$ROOT/dist/智创聚核.apk"
$BT/apksigner sign --ks build/aicouncil.jks --ks-pass pass:aicouncil123 --key-pass pass:aicouncil123 --out "$OUT" build/aligned.apk
rm -f "$OUT.idsig"
$BT/apksigner verify --print-certs "$OUT" | head -5
$BT/zipalign -c -p 4 "$OUT" && echo "zipalign OK"
ls -lh "$OUT"
