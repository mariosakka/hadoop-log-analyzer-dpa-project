#!/usr/bin/env bash
set -euo pipefail

INPUT_LOCAL="sample-data/access.log"
INPUT_HDFS_DIR="/input"
INPUT_HDFS_FILE="/input/access.log"
TMP_CONTAINER_FILE="/tmp/access.log"

if [[ ! -f "${INPUT_LOCAL}" ]]; then
  echo "Missing ${INPUT_LOCAL}. Run ./scripts/generate-logs.sh first."
  exit 1
fi

./scripts/wait-for-hadoop.sh

docker compose exec -T namenode hdfs dfs -mkdir -p "${INPUT_HDFS_DIR}"
docker compose exec -T namenode hdfs dfs -rm -f "${INPUT_HDFS_FILE}" >/dev/null 2>&1 || true
docker compose cp "${INPUT_LOCAL}" "namenode:${TMP_CONTAINER_FILE}"
docker compose exec -T namenode hdfs dfs -put -f "${TMP_CONTAINER_FILE}" "${INPUT_HDFS_FILE}"
docker compose exec -T namenode rm -f "${TMP_CONTAINER_FILE}"
docker compose exec -T namenode hdfs dfs -ls "${INPUT_HDFS_DIR}"
