#!/bin/bash
set -e
SDK=${ANDROID_HOME:-/home/user/android-sdk}
BT=$SDK/build-tools/34.0.0
AJAR=$SDK/platforms/android-34/android.jar
export JAVA_HOME=${JAVA_HOME:-/home/user/jdk17}
export PATH=$JAVA_HOME/bin:$BT:$PATH

cd "$(dirname "$0")"
mkdir -p libs
if [ ! -f libs/ecj.jar ]; then
  curl -fSL https://repo1.maven.org/maven2/org/eclipse/jdt/core/compiler/ecj/4.6.1/ecj-4.6.1.jar -o libs/ecj.jar
fi
if [ ! -f libs/d8.jar ]; then
  cp "$BT/lib/d8.jar" libs/d8.jar
fi

rm -rf build/gen build/classes build/dex build/unsigned.apk build/aligned.apk build/res.zip
mkdir -p build/gen build/classes build/dex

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
    -dname "CN=AI Council, OU=AI Council, O=AICouncil, L=Beijing, C=CN" >/dev/null 2>&1
fi

echo "[6/6] apksigner"
OUT="/home/user/Doubao/chats/38463215975532546/AI议事厅-v2.1.apk"
$BT/apksigner sign --ks build/aicouncil.jks --ks-pass pass:aicouncil123 --key-pass pass:aicouncil123 --out "$OUT" build/aligned.apk
$BT/apksigner verify --print-certs "$OUT" | head -5
$BT/zipalign -c -p 4 "$OUT" && echo "zipalign OK"
ls -lh "$OUT"
