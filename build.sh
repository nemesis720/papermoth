#!/usr/bin/env bash
# Tests and builds hush.apk with Ubuntu's own Android tools:
#   sudo apt install aapt apksigner zipalign android-framework-res dalvik-exchange libandroid-23-java default-jdk zip
# Signing: set KEYSTORE and KEYSTORE_PASSWORD, or it makes a throwaway test key.
set -euo pipefail
cd "$(dirname "$0")"; rm -rf out hush.apk; mkdir -p out/{gen,classes,tests}
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar
FRAMEWORK=$(find /usr/share -name framework-res.apk | head -1)
aapt2 compile --dir res -o out/res.zip
cp -r assets out/assets
# aapt2 makes R.java, the app is compiled, then the word list is packed and added
aapt2 link -o out/raw.apk -I "$FRAMEWORK" --manifest AndroidManifest.xml --java out/gen out/res.zip
javac -nowarn -Xlint:-options -encoding UTF-8 -source 8 -target 8 -proc:none -bootclasspath "$SDK" -d out/classes $(find src out/gen -name '*.java')
javac -nowarn -cp out/classes -d out/tests tools/Pack.java
java -cp out/tests:out/classes io.github.nemesis720.hush.Pack data/words.txt out/assets/words.bin
(cd out && zip -qr raw.apk assets)
javac -nowarn -encoding UTF-8 -cp out/classes -d out/tests tests/Tests.java
java -cp out/tests:out/classes io.github.nemesis720.hush.Tests
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/classes
(cd out && zip -q raw.apk classes.dex && zipalign -f 4 raw.apk aligned.apk)

# The promises. The build stops if one is broken.
stop() { echo "PROMISE BROKEN: $1"; exit 1; }
PERMS=$(aapt dump permissions out/aligned.apk | grep -i 'uses-permission' || true)
[ -z "$PERMS" ] || stop "asks for a permission: $PERMS"
BAD=$(strings -a out/classes.dex | grep -E 'Ljava(x)?/net/|Ljava/nio/channels/|Landroid/net/|Landroid/webkit/|ClipboardManager|Landroid/util/Log;|DexClassLoader|Ljava/io/File|LambdaMetafactory' || true)
[ -z "$BAD" ] || stop "contains code for the internet, clipboard, logs or files: $BAD"
OTHER=$(grep -rlE 'SharedPreferences\.Editor|\.edit\(\)|openFileOutput|SQLite' src | grep -v '/Store.java' || true)
[ -z "$OTHER" ] || stop "saves something outside Store.java: $OTHER"

if [ -z "${KEYSTORE:-}" ]; then
  KEYSTORE=out/test.jks KEYSTORE_PASSWORD=throwaway
  keytool -genkeypair -alias hush -keystore $KEYSTORE -storepass $KEYSTORE_PASSWORD -keyalg RSA -keysize 3072 -validity 10000 -dname CN=Test 2>/dev/null
fi
export KEYSTORE_PASSWORD
apksigner sign --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASSWORD --out hush.apk out/aligned.apk
rm -f hush.apk.idsig
echo "hush.apk  $(stat -c %s hush.apk) bytes, no permissions, no internet code"
