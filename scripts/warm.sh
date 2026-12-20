#!/usr/bin/env bash
# Acorda os serviços no Render na ordem certa: catálogo primeiro, pedido depois.
set -uo pipefail

CATALOGO_URL="${CATALOGO_URL:-https://catalogo-service-z4j4.onrender.com}"
PEDIDO_URL="${PEDIDO_URL:-https://pedido-service-td0l.onrender.com}"
WAIT_SECONDS="${WAIT_SECONDS:-120}"

wait_for() {
  local name="$1" url="$2" deadline=$((SECONDS + WAIT_SECONDS))
  while [ "$SECONDS" -lt "$deadline" ]; do
    if curl -fsS --max-time 10 "$url" >/dev/null 2>&1; then
      echo "OK   $name"
      return 0
    fi
    sleep 5
  done
  echo "TIMEOUT $name (não respondeu em ${WAIT_SECONDS}s)" >&2
  return 1
}

wait_for "catalogo /produtos" "$CATALOGO_URL/produtos" || exit 1
wait_for "pedido /pedidos" "$PEDIDO_URL/pedidos" || exit 1
echo "Pronto: agora pode testar o POST /pedidos."