#!/usr/bin/env bash
# Compila NavBLOK sin Gradle: aapt2 + javac + d8 + zipalign + apksigner
# Requisitos: JDK 17 y Android SDK (platform android-34 + build-tools 34.0.0).
# Variables opcionales: JAVA_HOME y ANDROID_HOME (o ANDROID_SDK_ROOT).
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
# Ruta usada en el entorno de desarrollo del autor, si existe.
if [ ! -d "$SDK" ] && [ -d "$HOME/workspace/android-tools/sdk" ]; then
  SDK="$HOME/workspace/android-tools/sdk"
  [ -z "${JAVA_HOME:-}" ] && export JAVA_HOME="$HOME/workspace/android-tools/jdk"
fi
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
[ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH"

for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$ANDROID_JAR"; do
  if [ ! -e "$f" ]; then
    echo "Falta: $f" >&2
    echo "Instala JDK 17 y Android SDK 34, o define JAVA_HOME y ANDROID_HOME." >&2
    exit 1
  fi
done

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
  --version-code 14 \
  --version-name 2.6.1 \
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
(cd build/dex && zip -q ../unsigned.apk classes.dex)

echo "== zipalign =="
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

# Llave de depuración LOCAL: se genera si no existe y está en .gitignore.
# Nunca subas debug.keystore a un repositorio.
if [ ! -f debug.keystore ]; then
  echo "== generar debug.keystore local =="
  keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
    -alias egxdebug -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=NavBLOK, O=Edgar Giovani Escamilla, C=MX" >/dev/null 2>&1
fi

echo "== firmar =="
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android \
  --ks-key-alias egxdebug --key-pass pass:android \
  --out EGX.apk build/aligned.apk

echo "== verificar =="
"$BT/apksigner" verify EGX.apk
ls -lh EGX.apk
echo "OK: EGX.apk listo"
