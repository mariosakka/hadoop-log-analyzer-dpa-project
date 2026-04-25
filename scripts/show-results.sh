#!/usr/bin/env bash
set -euo pipefail

show_top() {
  local title=$1
  local hdfs_path=$2
  echo
  echo "=== ${title} (${hdfs_path}) ==="
  docker compose exec -T namenode sh -c \
    "hdfs dfs -cat ${hdfs_path}/part-r-* 2>/dev/null | sort -k2,2nr | head -n 15" || true
}

show_top "URL Counts (Top 15)" "/output/url-counts"
show_top "IP Counts (Top 15)" "/output/ip-counts"
show_top "Status Counts (Top 15)" "/output/status-counts"
show_top "Hour Counts (Top 15)" "/output/hour-counts"
