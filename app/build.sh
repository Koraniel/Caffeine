#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
app="$PWD"
mkdir -p work
cd work

# CI builds without a key. Signing runs on a separate machine.
if [[ ${1:-} == --unsigned && $# == 2 ]]; then
  tag=$2
  if [[ ! $tag =~ ^v([1-9][0-9]{0,3})\.(0|[1-9][0-9]{0,2})(\.(0|[1-9][0-9]{0,2}))?$ ]]; then
    echo 'Expected a release tag like v1.1 or v1.1.2' >&2
    exit 2
  fi
  major=${BASH_REMATCH[1]}
  minor=${BASH_REMATCH[2]}
  patch=${BASH_REMATCH[4]:-0}
  (( major <= 2099 )) || exit 2
  code=$((major * 1000000 + minor * 1000 + patch))
  set -- --replace-version --version-name "${tag#v}" --version-code "$code"
  export PATH="${ANDROID_HOME:?}/build-tools/35.0.0:$PATH"
  sdk="$ANDROID_HOME/platforms/android-35/android.jar"
elif [[ $# == 0 && ${GITHUB_ACTIONS:-} != true ]]; then
  if [ ! -d android-15 ]; then curl -fLSs https://dl.google.com/android/repository/build-tools_r35_macosx.zip -o bt.zip; unzip -qo bt.zip; fi
  if [ ! -d android-35 ]; then curl -fLSs https://dl.google.com/android/repository/platform-35_r02.zip -o p.zip; unzip -qo p.zip; fi
  if [ ! -d amazon-corretto-17.jdk ]; then curl -fLSs https://corretto.aws/downloads/latest/amazon-corretto-17-aarch64-macos-jdk.tar.gz -o java.tar.gz; tar xzf java.tar.gz; fi
  export JAVA_HOME="$PWD/amazon-corretto-17.jdk/Contents/Home"
  export PATH="$JAVA_HOME/bin:$PWD/android-15:$PATH"
  sdk="$PWD/android-35/android.jar"
else
  echo 'Usage: build.sh [--unsigned v1.1]' >&2
  exit 2
fi

# Keep removed resources and classes out of subsequent builds.
tmp=$(mktemp -d "$PWD/build.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
mkdir native-classes dex apk-assets
aapt2 compile --dir "$app/res" -o res.zip
cp "$app/assets/words.txt" apk-assets/
cp -R "$app/assets/clock" "$app/assets/cities" apk-assets/
aapt2 link -0 cdb -A apk-assets -I "$sdk" --manifest "$app/AndroidManifest.xml" "$@" --java . -o base.apk res.zip
javac -encoding UTF-8 --release 17 -classpath "$sdk" -d native-classes ru/signalwatch/R.java "$app"/src/ru/signalwatch/*.java
d8 --min-api 34 --lib "$sdk" --output dex native-classes/ru/signalwatch/*.class
zip -qj base.apk dex/classes.dex
zipalign -f 4 base.apk aligned.apk
if (( $# )); then
  mv aligned.apk "$app/work/unsigned.apk"
  exit 0
fi

umask 077
if [ ! -f "$app/release.p12" ]; then
  openssl rand -hex 24 > "$app/password"
  keytool -genkeypair -keystore "$app/release.p12" -alias mayak -storepass:file "$app/password" -keyalg RSA -keysize 3072 -validity 10000 -dname CN=Mayak
fi
apksigner sign --ks "$app/release.p12" --ks-pass "file:$app/password" --out "$app/Caffeine.apk" aligned.apk
apksigner verify --verbose "$app/Caffeine.apk"
