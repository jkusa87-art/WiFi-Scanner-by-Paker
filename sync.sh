#!/bin/sh
# Kopiuje pliki wspólne do web/ i desktop/app/
set -eu
cd "$(dirname "$0")"
for f in i18n.js paker-settings-sdk.js settings-profile-ui.js settings-profile.css paker-theme.js paker-ads.js parsers.js oui.js app.js style.css; do cp shared/$f web/$f; cp shared/$f desktop/app/$f; done
mkdir -p android/app/src/main/assets; cp shared/oui.txt android/app/src/main/assets/oui.txt
cp shared/icon.png web/icon.png; cp shared/icon.png desktop/app/icon.png
