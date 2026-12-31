#!/bin/bash
# Android SDK だけでAPKを作る。必要: JDK 17以上、platforms;android-36、build-tools;36.0.0
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:?ANDROID_HOME を設定してください}; BT=$SDK/build-tools/36.0.0; JAR=$SDK/platforms/android-36/android.jar
rm -rf build; mkdir -p build/classes
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml -o build/a.apk build/res.zip
javac -encoding UTF-8 -source 17 -target 17 -Xlint:-options -cp "$JAR" -d build/classes src/jp/example/akari/*.java
"$BT/d8" --release --min-api 33 --lib "$JAR" --output build $(find build/classes -name '*.class')
(cd build && zip -q a.apk classes.dex)
"$BT/zipalign" -f 4 build/a.apk build/b.apk
# 同じ鍵で署名しないと上書き更新できない。key.jks は秘密なのでコミットしない(パスワードは飾りで、守るのはファイルのほう)
[ -f key.jks ] || keytool -genkeypair -keystore key.jks -storepass akari-local -alias akari -keyalg RSA -keysize 2048 -validity 10000 -dname CN=akari
"$BT/apksigner" sign --ks key.jks --ks-pass pass:akari-local --out akari.apk build/b.apk
rm -rf build akari.apk.idsig
echo "akari.apk を作成しました"
