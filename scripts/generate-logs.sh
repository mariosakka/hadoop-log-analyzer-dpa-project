#!/usr/bin/env bash
set -euo pipefail

COUNT="${1:-${LOG_LINES:-3262000}}"
OUT_FILE="sample-data/access.log"
WORKERS="${WORKERS:-$(nproc)}"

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

generate_chunk() {
  local lines=$1
  local out=$2
  local methods=("GET" "POST" "PUT" "DELETE")
  local urls=("/" "/login" "/logout" "/dashboard" "/products" "/products/1"
              "/products/2" "/api/users" "/api/orders" "/api/payments"
              "/search" "/static/app.js")
  {
    for ((i=1; i<=lines; i++)); do
      method="${methods[$((RANDOM % 4))]}"
      url="${urls[$((RANDOM % 12))]}"

      local roll=$((RANDOM % 100))
      if   (( roll < 70 )); then status=200
      elif (( roll < 78 )); then status=301
      elif (( roll < 84 )); then status=302
      elif (( roll < 88 )); then status=400
      elif (( roll < 91 )); then status=401
      elif (( roll < 94 )); then status=403
      elif (( roll < 97 )); then status=404
      elif (( roll < 98 )); then status=500
      elif (( roll < 99 )); then status=502
      else status=503
      fi

      size=$((RANDOM % 6500 + 120))
      printf -v ip "%d.%d.%d.%d" \
        "$((RANDOM % 256))" "$((RANDOM % 256))" \
        "$((RANDOM % 256))" "$((RANDOM % 256))"
      printf -v timestamp "25/Apr/2026:%02d:%02d:%02d +0000" \
        "$((RANDOM % 24))" "$((RANDOM % 60))" "$((RANDOM % 60))"

      printf '%s - - [%s] "%s %s HTTP/1.1" %s %s\n' \
        "$ip" "$timestamp" "$method" "$url" "$status" "$size"
    done
  } > "$out"
}

export -f generate_chunk

echo "Generating ${COUNT} log lines into ${OUT_FILE} using ${WORKERS} workers..."

chunk_size=$(( COUNT / WORKERS ))
remainder=$(( COUNT % WORKERS ))

pids=()
tmp_files=()

for ((w=0; w<WORKERS; w++)); do
  local_count=$chunk_size
  (( w == WORKERS - 1 )) && local_count=$(( chunk_size + remainder ))
  tmp="sample-data/.chunk_${w}.tmp"
  tmp_files+=("$tmp")
  generate_chunk "$local_count" "$tmp" &
  pids+=($!)
done

for pid in "${pids[@]}"; do
  wait "$pid"
done

cat "${tmp_files[@]}" > "${OUT_FILE}"
rm -f "${tmp_files[@]}"

echo "Done."
