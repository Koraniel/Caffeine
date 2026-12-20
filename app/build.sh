#!/bin/bash
set -eu
cd "$(dirname "$0")"
mkdir -p work
cd work
if [ ! -d android-15 ]; then curl -fLSs https://dl.google.com/android/repository/build-tools_r35_macosx.zip -o bt.zip; unzip -qo bt.zip; fi
if [ ! -d android-35 ]; then curl -fLSs https://dl.google.com/android/repository/platform-35_r02.zip -o p.zip; unzip -qo p.zip; fi
if [ ! -d amazon-corretto-17.jdk ]; then curl -fLSs https://corretto.aws/downloads/latest/amazon-corretto-17-aarch64-macos-jdk.tar.gz -o java.tar.gz; tar xzf java.tar.gz; fi
export JAVA_HOME="$PWD/amazon-corretto-17.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PWD/android-15:$PATH"
sdk="$PWD/android-35/android.jar"
mkdir -p native-classes dex
aapt2 compile --dir ../res -o res.zip
mkdir -p apk-assets
cp ../assets/words.txt apk-assets/
aapt2 link -A apk-assets -I "$sdk" --manifest ../AndroidManifest.xml --java . -o base.apk res.zip
javac -encoding UTF-8 --release 17 -classpath "$sdk" -d native-classes ru/signalwatch/R.java ../src/ru/signalwatch/*.java
d8 --min-api 34 --lib "$sdk" --output dex native-classes/ru/signalwatch/*.class
zip -qj base.apk dex/classes.dex
zipalign -f 4 base.apk aligned.apk
umask 077
if [ ! -f ../release.p12 ]; then
 openssl rand -hex 24 > ../password
 keytool -genkeypair -keystore ../release.p12 -alias mayak -storepass:file ../password -keyalg RSA -keysize 3072 -validity 10000 -dname CN=Mayak
fi
apksigner sign --ks ../release.p12 --ks-pass file:../password --out ../Caffeine.apk aligned.apk
apksigner verify --verbose ../Caffeine.apk
