#!/usr/bin/env bash
# Run once inside GitHub Codespaces or Firebase Studio (or anywhere with git):
#   bash scripts/enable-cloud-build.sh
# It moves the GitHub Actions workflow and the Codespaces config into the folders
# GitHub expects, then commits and pushes them.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .github/workflows .devcontainer
cp cloud-setup/build-apk.yml .github/workflows/build-apk.yml
cp cloud-setup/devcontainer.json .devcontainer/devcontainer.json
chmod +x gradlew scripts/*.sh
git add .github .devcontainer gradlew scripts
git commit -m "Enable cloud APK build" || true
git push || echo "Push manually when ready."
echo "Done. Every push now builds the APK under the repo's Actions tab."
