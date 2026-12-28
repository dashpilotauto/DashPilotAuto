#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
for test in stripe_backend/tests/*_test.mjs; do node "$test"; done
./gradlew :app:assembleRelease :app:testDebugUnitTest
npx --yes wrangler@4.177.0 deploy --config stripe_backend/wrangler.jsonc --dry-run
echo "Preflight completado. No se publicó nada."
