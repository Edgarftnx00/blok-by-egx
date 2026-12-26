#!/usr/bin/env bash
# Compila NavBLOK sin Gradle: aapt2 + javac + d8 + zipalign + apksigner
set -euo pipefail
cd "$(dirname "$0")"

TOOLS="$HOME/workspace/android-tools"
export JAVA_HOME="$TOOLS/jdk"
BT="$TOOLS/sdk/build-tools/34.0.0"
ANDROID_JAR="$TOOLS/sdk/platforms/android-34/android.jar"
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf build
mkdir -p build/compiled build/classes build/dex build/gen

echo "== aapt2 compile =="
"$BT/aapt2" compile --dir res -o build/compiled/res.zip

echo "== aapt2 link =="
"$BT/aapt2" link \
  -o build/unsigned.apk \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  -A assets \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 26 \
  --version-name 4.0 \
  --java build/gen \
  build/compiled/res.zip

echo "== javac =="
find src build/gen -name '*.java' > build/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -classpath "$ANDROID_JAR" \
  -d build/classes @build/sources.txt

echo "== d8 =="
"$BT/d8" --release --min-api 26 --lib "$ANDROID_JAR" \
  --output build/dex $(find build/classes -name '*.class')

echo "== empaquetar dex =="
cd build/dex && zip -q ../unsigned.apk classes.dex && cd ../..

echo "== zipalign =="
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

echo "== keystore (si no existe) =="
if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
    -alias egxdebug -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=NavBLOK, O=Edgar Giovani Escamilla, C=MX" >/dev/null 2>&1
fi

echo "== firmar =="
mkdir -p "$HOME/workspace/your_files"
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android \
  --ks-key-alias egxdebug --key-pass pass:android \
  --out "$HOME/workspace/your_files/NavBLOK.apk" build/aligned.apk

echo "== verificar =="
"$BT/apksigner" verify --verbose "$HOME/workspace/your_files/NavBLOK.apk"
"$BT/aapt2" dump badging "$HOME/workspace/your_files/NavBLOK.apk" | head -8 || true
cp "$HOME/workspace/your_files/NavBLOK.apk" "$HOME/workspace/your_files/EGX.apk"
rm -f "$HOME/workspace/your_files/NavBLOK.zip"
(cd "$HOME/workspace/your_files" && zip -q NavBLOK.zip NavBLOK.apk)
ls -lh "$HOME/workspace/your_files/NavBLOK.apk" "$HOME/workspace/your_files/NavBLOK.zip"
echo "OK"
