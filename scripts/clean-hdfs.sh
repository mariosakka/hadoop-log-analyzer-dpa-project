#!/usr/bin/env bash
set -euo pipefail

./scripts/wait-for-hadoop.sh

docker compose exec -T namenode hdfs dfs -rm -r -f /input >/dev/null 2>&1 || true
docker compose exec -T namenode hdfs dfs -rm -r -f /output >/dev/null 2>&1 || true

echo "Removed /input and /output from HDFS (if they existed)."
