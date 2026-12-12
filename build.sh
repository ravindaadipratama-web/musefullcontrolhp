#!/usr/bin/env bash
# Build musefullcontrolhp APK tanpa Gradle: aapt2 -> aidl -> kotlinc -> d8 -> zipalign -> apksigner.
# Prasyarat: JDK 17, Android SDK (platform android-34, build-tools 34.0.0),
# kotlin-compiler di tools/kotlinc, jar Shizuku di tools/.
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/jdk/jdk-17.0.21+9}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_SDK:-$HOME/workspace/android-sdk}"
BT="$SDK/build-tools/36.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
KOTLINC="$PWD/tools/kotlinc/bin/kotlinc"
SIGN_DIR="${MFCH_SIGN_DIR:-$HOME/workspace/.fullkontrolhp-signing}"
KEYSTORE="$SIGN_DIR/fullkontrolhp.keystore"
# Password keystore dibaca dari file di folder signing (mode 600), tidak pernah di repo.
PASS_FILE="$SIGN_DIR/keystore.pass"

for f in "$ANDROID_JAR" "$BT/aapt2" "$BT/d8" "$BT/apksigner" "$KOTLINC" \
         tools/shizuku-api/classes.jar tools/shizuku-provider/classes.jar; do
  [ -e "$f" ] || { echo "HILANG: $f" >&2; exit 1; }
done

mkdir -p build/gen build/classes build/dex dist

echo "== aapt2 compile+link =="
"$BT/aapt2" compile --dir app/src/main/res -o build/res.zip
"$BT/aapt2" link -o build/unsigned.apk \
  -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  --java build/gen \
  build/res.zip

echo "== aidl =="
mkdir -p build/gen-aidl
"$BT/aidl" -I app/src/main/aidl -o build/gen-aidl \
  app/src/main/aidl/id/ravinda/musefullcontrolhp/IShell.aidl

echo "== kotlinc =="
find app/src/main/java build/gen build/gen-aidl -name '*.kt' -o -name '*.java' > build/sources.txt
"$KOTLINC" @build/sources.txt \
  -classpath "$ANDROID_JAR:tools/shizuku-api/classes.jar:tools/shizuku-provider/classes.jar" \
  -jvm-target 17 \
  -d build/classes

echo "== d8 =="
# Sertakan kotlin-stdlib dari distribusi kotlinc.
STDLIB="$(dirname "$KOTLINC")/../lib/kotlin-stdlib.jar"
"$BT/d8" --release --min-api 26 --lib "$ANDROID_JAR" --output build/dex \
  $(find build/classes -name '*.class') \
  tools/shizuku-api/classes.jar tools/shizuku-provider/classes.jar "$STDLIB"

echo "== kemas dex ke APK =="
cp build/unsigned.apk build/with-dex.apk
(cd build/dex && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f 4 build/with-dex.apk build/aligned.apk

echo "== signing =="
mkdir -p "$SIGN_DIR"; chmod 700 "$SIGN_DIR"
if [ ! -f "$KEYSTORE" ]; then
  if [ ! -f "$PASS_FILE" ]; then
    head -c 24 /dev/urandom | base64 > "$PASS_FILE"
    chmod 600 "$PASS_FILE"
  fi
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" \
    -alias fullkontrolhp -keyalg RSA -keysize 2048 -validity 9125 \
    -dname "CN=fullkontrolhp, O=Ravinda, C=ID" \
    -storepass:file "$PASS_FILE" -keypass:file "$PASS_FILE"
  chmod 600 "$KEYSTORE"
  echo "Keystore baru dibuat di $KEYSTORE (backup folder ini, jangan commit)."
fi
MFCH_KS_PASS="$(cat "$PASS_FILE")"
export MFCH_KS_PASS
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias fullkontrolhp \
  --ks-pass "env:MFCH_KS_PASS" --key-pass "env:MFCH_KS_PASS" \
  --out dist/musefullcontrolhp.apk build/aligned.apk
unset MFCH_KS_PASS

echo "== verifikasi =="
"$BT/apksigner" verify --verbose dist/musefullcontrolhp.apk
"$BT/aapt2" dump badging dist/musefullcontrolhp.apk | sed -n "1,5p"
sha256sum dist/musefullcontrolhp.apk
ls -la dist/musefullcontrolhp.apk
