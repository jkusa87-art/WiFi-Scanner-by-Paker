#!/bin/sh
# Kopiuje pliki wspólne do web/ i desktop/app/
cd "$(dirname "$0")"
for f in parsers.js app.js style.css; do cp shared/$f web/$f; cp shared/$f desktop/app/$f; done
cp shared/icon.svg web/icon.svg
