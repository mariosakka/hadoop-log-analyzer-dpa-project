#!/usr/bin/env bash
set -euo pipefail

TIMEOUT_SECONDS="${1:-180}"
START_TS="$(date +%s)"

echo "Waiting for HDFS to become ready (timeout: ${TIMEOUT_SECONDS}s)..."

while true; do
  if docker compose exec -T namenode hdfs dfs -ls / >/dev/null 2>&1; then
    echo "HDFS is ready."
    exit 0
  fi

  NOW_TS="$(date +%s)"
  ELAPSED="$((NOW_TS - START_TS))"
  if [[ "${ELAPSED}" -ge "${TIMEOUT_SECONDS}" ]]; then
    echo "Timed out waiting for Hadoop services to become ready."
    exit 1
  fi

  sleep 3
done
