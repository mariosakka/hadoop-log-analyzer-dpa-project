#!/usr/bin/env bash
set -euo pipefail

COUNT="${1:-${LOG_LINES:-100000}}"
OUT_FILE="sample-data/access.log"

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
  if (( roll < 70 )); then echo 200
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

echo "Generating ${COUNT} log lines into ${OUT_FILE}..."
: > "${OUT_FILE}"

for ((i=0; i<COUNT; i++)); do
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
done

echo "Done: ${OUT_FILE}"
