#!/usr/bin/env bash
set -euo pipefail

COUNT="${1:-${LOG_LINES:-100000}}"
OUT_FILE="sample-data/access.log"
STATS_FILE="sample-data/generate-stats.tmp"
FLUSH_EVERY=1000

mkdir -p sample-data

METHODS=("GET" "POST" "PUT" "DELETE")
URLS=(
  "/"
  "/login"
  "/logout"
  "/dashboard"
  "/products"
  "/products/1"
  "/products/2"
  "/api/users"
  "/api/orders"
  "/api/payments"
  "/search"
  "/static/app.js"
)

random_status() {
  local roll=$((RANDOM % 100))
  if   (( roll < 70 )); then echo 200
  elif (( roll < 78 )); then echo 301
  elif (( roll < 84 )); then echo 302
  elif (( roll < 88 )); then echo 400
  elif (( roll < 91 )); then echo 401
  elif (( roll < 94 )); then echo 403
  elif (( roll < 97 )); then echo 404
  elif (( roll < 98 )); then echo 500
  elif (( roll < 99 )); then echo 502
  else echo 503
  fi
}

random_ip() {
  printf "%d.%d.%d.%d" "$((RANDOM % 256))" "$((RANDOM % 256))" "$((RANDOM % 256))" "$((RANDOM % 256))"
}

declare -A url_counts
declare -A status_counts
declare -A method_counts

flush_stats() {
  local done=$1
  local pct=$(( done * 100 / COUNT ))
  {
    printf "Progress: %d / %d (%d%%)\n" "$done" "$COUNT" "$pct"

    printf "\nURL Counts:\n"
    for url in "${!url_counts[@]}"; do
      printf "%d\t%s\n" "${url_counts[$url]}" "$url"
    done | sort -rn | awk '{printf "  %-25s %d\n", $2, $1}'

    printf "\nStatus Code Counts:\n"
    for status in "${!status_counts[@]}"; do
      printf "%d\t%s\n" "${status_counts[$status]}" "$status"
    done | sort -rn | awk '{printf "  %-10s %d\n", $2, $1}'

    printf "\nMethod Counts:\n"
    for method in "${!method_counts[@]}"; do
      printf "%d\t%s\n" "${method_counts[$method]}" "$method"
    done | sort -rn | awk '{printf "  %-10s %d\n", $2, $1}'
  } > "${STATS_FILE}"
}

echo "Generating ${COUNT} log lines into ${OUT_FILE}..."
echo "Live stats: ${STATS_FILE}"
: > "${OUT_FILE}"
: > "${STATS_FILE}"

for ((i=1; i<=COUNT; i++)); do
  method="${METHODS[$((RANDOM % ${#METHODS[@]}))]}"
  url="${URLS[$((RANDOM % ${#URLS[@]}))]}"
  status="$(random_status)"
  size=$((RANDOM % 6500 + 120))
  hour=$((RANDOM % 24))
  minute=$((RANDOM % 60))
  second=$((RANDOM % 60))
  printf -v timestamp "25/Apr/2026:%02d:%02d:%02d +0000" "${hour}" "${minute}" "${second}"
  ip="$(random_ip)"

  printf '%s - - [%s] "%s %s HTTP/1.1" %s %s\n' \
    "${ip}" "${timestamp}" "${method}" "${url}" "${status}" "${size}" \
    >> "${OUT_FILE}"

  url_counts["$url"]=$(( ${url_counts["$url"]:-0} + 1 ))
  status_counts["$status"]=$(( ${status_counts["$status"]:-0} + 1 ))
  method_counts["$method"]=$(( ${method_counts["$method"]:-0} + 1 ))

  if (( i % FLUSH_EVERY == 0 )); then
    flush_stats "$i"
  fi
done

flush_stats "$COUNT"
echo "Done. Final stats: ${STATS_FILE}"
