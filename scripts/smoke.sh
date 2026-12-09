#!/usr/bin/env bash
# Offline smoke: chunking, file-backed search, and the retrieve/ask path with mocked model clients.
set -euo pipefail
cd "$(dirname "$0")/.."

if command -v mvn >/dev/null 2>&1; then
  mvn -q test
else
  echo "mvn is not on PATH. Install Maven 3.9+ or use the Maven Wrapper (./mvnw test)." >&2
  exit 1
fi

echo
echo "Offline smoke passed."
echo "To try a real embedding + chat endpoint, export the variables in .env.example and follow README.md."
