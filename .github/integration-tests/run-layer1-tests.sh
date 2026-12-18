#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$repo_root"

if ! docker info >/dev/null 2>&1; then
  echo "ERROR: Docker is not running. Start Docker and retry."
  echo "❌ Layer 1 integration tests FAILED"
  exit 1
fi

if ! ./mvnw clean verify -Dgroups=Layer1; then
  echo "❌ Layer 1 integration tests FAILED"
  exit 1
fi

if ! node ./scripts/phase-12-e2e.mjs; then
  echo "❌ Layer 1 integration tests FAILED"
  exit 1
fi

echo "✅ Layer 1 integration tests PASSED"
