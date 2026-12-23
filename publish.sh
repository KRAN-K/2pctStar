#!/bin/bash
# Builds the APK and writes the files the in-app update check reads. Same settings as build.sh.
set -euo pipefail
cd "$(dirname "$0")"
./build.sh
mkdir -p release
cp build/2pctStar.apk release/2pctStar.apk
python3 - "${1:-}" <<'PY'
import json, re, sys
m = open("AndroidManifest.xml", encoding="utf-8").read()
json.dump({"versionCode": int(re.search(r'versionCode="(\d+)"', m)[1]),
           "versionName": re.search(r'versionName="([^"]+)"', m)[1], "notes": sys.argv[1]}, open("update.json", "w"))
PY
echo "Wrote release/2pctStar.apk and update.json. Commit and push them."
