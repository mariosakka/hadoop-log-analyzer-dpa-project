#!/usr/bin/env bash
set -euo pipefail

JAR_LOCAL="${1:-app/target/hadoop-log-analyzer-1.0.0.jar}"
JAR_PATH="/tmp/hadoop-log-analyzer-1.0.0.jar"
MAIN_CLASS="com.example.hadooploganalyzer.LogAnalyzerDriver"
INPUT="/input/access.log"

if [[ ! -f "${JAR_LOCAL}" ]]; then
  echo "Jar not found at ${JAR_LOCAL}."
  echo "Build first: make build"
  exit 1
fi

./scripts/wait-for-hadoop.sh

if ! docker compose exec -T namenode hdfs dfs -test -e "${INPUT}"; then
  echo "Missing HDFS input ${INPUT}. Run make upload first."
  exit 1
fi

docker compose cp "${JAR_LOCAL}" "namenode:${JAR_PATH}"

OUTPUTS=(
  "/output/url-counts"
  "/output/ip-counts"
  "/output/status-counts"
  "/output/hour-counts"
)

for out in "${OUTPUTS[@]}"; do
  docker compose exec -T namenode hdfs dfs -rm -r -f "${out}" >/dev/null 2>&1 || true
done

docker compose exec -T namenode hadoop jar "${JAR_PATH}" "${MAIN_CLASS}" url "${INPUT}" "/output/url-counts"
docker compose exec -T namenode hadoop jar "${JAR_PATH}" "${MAIN_CLASS}" ip "${INPUT}" "/output/ip-counts"
docker compose exec -T namenode hadoop jar "${JAR_PATH}" "${MAIN_CLASS}" status "${INPUT}" "/output/status-counts"
docker compose exec -T namenode hadoop jar "${JAR_PATH}" "${MAIN_CLASS}" hour "${INPUT}" "/output/hour-counts"

docker compose exec -T namenode rm -f "${JAR_PATH}"

echo "MapReduce jobs completed."
