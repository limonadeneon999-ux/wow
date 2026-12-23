#!/usr/bin/env bash
# Installe la chaîne de compilation Android si elle manque (conteneur neuf).
# Idempotent : ne retélécharge rien si tout est déjà là.
set -u
JDK_DIR="$HOME/tools/jdk17"
SDK_DIR="$HOME/android-sdk"
KEYSTORE="/tmp/orbit-release.jks"

if [ ! -x "$JDK_DIR/bin/javac" ]; then
  echo "→ JDK 17"
  mkdir -p "$HOME/tools" /tmp/dl
  curl -sL "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse" -o /tmp/dl/jdk17.tar.gz
  tar xzf /tmp/dl/jdk17.tar.gz -C "$HOME/tools"
  rm -rf "$JDK_DIR"
  mv "$HOME"/tools/jdk-17* "$JDK_DIR"
fi

if [ ! -x "$SDK_DIR/build-tools/35.0.0/aapt2" ]; then
  echo "→ SDK Android 35"
  mkdir -p "$SDK_DIR/cmdline-tools" /tmp/dl
  curl -sL "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" -o /tmp/dl/cmdtools.zip
  rm -rf "$SDK_DIR/cmdline-tools-tmp"
  python3 -m zipfile -e /tmp/dl/cmdtools.zip "$SDK_DIR/cmdline-tools-tmp"
  rm -rf "$SDK_DIR/cmdline-tools/latest"
  mv "$SDK_DIR/cmdline-tools-tmp/cmdline-tools" "$SDK_DIR/cmdline-tools/latest"
  chmod -R +x "$SDK_DIR/cmdline-tools/latest/bin"
  export JAVA_HOME="$JDK_DIR"
  yes | "$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK_DIR" --licenses > /tmp/dl/licences.log 2>&1
  "$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK_DIR" \
    "platform-tools" "platforms;android-35" "build-tools;35.0.0" > /tmp/dl/sdk.log 2>&1
fi

if [ ! -f "$KEYSTORE" ]; then
  echo "→ clé de signature locale"
  "$JDK_DIR/bin/keytool" -genkeypair -keystore "$KEYSTORE" -alias orbit -keyalg RSA -keysize 2048 \
    -validity 10950 -storepass orbitlocal123 -keypass orbitlocal123 \
    -dname "CN=ORBIT, OU=Local, O=ORBIT, L=Montreal, ST=QC, C=CA" > /dev/null 2>&1
fi

cat > "$HOME/orbit-env.sh" <<ENV
export JAVA_HOME="$JDK_DIR"
export ANDROID_HOME="$SDK_DIR"
export PATH="\$JAVA_HOME/bin:\$PATH"
ENV
echo "→ environnement prêt : source ~/orbit-env.sh"
