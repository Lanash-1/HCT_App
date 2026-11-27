#!/usr/bin/env bash
# Catalyst deploys each function directory on its own, so the pure logic in shared/ (the tested
# source of truth) is copied into every function before a deploy. The copies are gitignored.
# An FCM service-account JSON in secrets/ (gitignored) is copied alongside, if present.
set -euo pipefail
cd "$(dirname "$0")/.."
for fn in functions/*/; do
  rm -rf "${fn}shared"
  mkdir -p "${fn}shared"
  find shared -maxdepth 1 -name '*.js' ! -name '*.test.js' -exec cp {} "${fn}shared/" \;
  if [ -f secrets/fcm-service-account.json ]; then cp secrets/fcm-service-account.json "${fn}fcm-service-account.json"; fi
done
echo "shared/ synced into: $(ls -d functions/*/ | tr '\n' ' ')"
