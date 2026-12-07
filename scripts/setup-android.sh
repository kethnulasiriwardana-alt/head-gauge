#!/usr/bin/env bash
# Installs the Android SDK command-line tools so ./gradlew can build the APK
# inside GitHub Codespaces or Firebase Studio. Nothing is installed on your own computer.
set -euo pipefail

SDK="${ANDROID_HOME:-$HOME/android-sdk}"
TOOLS_ZIP="commandlinetools-linux-11076708_latest.zip"

if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  echo "Downloading Android command-line tools..."
  mkdir -p "$SDK/cmdline-tools"
  cd /tmp
  curl -fsSL -o "$TOOLS_ZIP" "https://dl.google.com/android/repository/$TOOLS_ZIP"
  unzip -q -o "$TOOLS_ZIP" -d "$SDK/cmdline-tools"
  rm -rf "$SDK/cmdline-tools/latest"
  mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm -f "$TOOLS_ZIP"
  cd - >/dev/null
fi

export PATH="$SDK/cmdline-tools/latest/bin:$SDK/platform-tools:$PATH"
yes | sdkmanager --licenses >/dev/null || true
sdkmanager "platform-tools" "platforms;android-34" "build-tools;34.0.0"

# Tell Gradle where the SDK is.
echo "sdk.dir=$SDK" > "$(git rev-parse --show-toplevel 2>/dev/null || pwd)/local.properties"
echo "Android SDK ready at $SDK. Build with: ./gradlew assembleDebug"
