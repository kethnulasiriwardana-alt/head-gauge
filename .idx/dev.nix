# Firebase Studio workspace config.
# On first open it installs JDK 17 and the Android SDK, then you can run ./gradlew assembleDebug.
{ pkgs, ... }: {
  channel = "stable-24.05";

  packages = [
    pkgs.jdk17
    pkgs.unzip
    pkgs.curl
    pkgs.git
  ];

  env = {
    ANDROID_HOME = "/home/user/android-sdk";
    ANDROID_SDK_ROOT = "/home/user/android-sdk";
  };

  idx = {
    extensions = [ "fwcd.kotlin" ];
    workspace = {
      onCreate = {
        android-sdk = "bash scripts/setup-android.sh";
      };
    };
  };
}
