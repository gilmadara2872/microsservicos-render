#!/usr/bin/env bash
# Smoke test rápido. Rode depois de ./scripts/warm.sh.
set -uo pipefail

CATALOGO_URL="${CATALOGO_URL:-https://catalogo-service-z4j4.onrender.com}"
PEDIDO_URL="${PEDIDO_URL:-https://pedido-service-td0l.onrender.com}"
BODY="$(mktemp)"
trap 'rm -f "$BODY"' EXIT

PASS=0
FAIL=0

get() {
  CODE=$(curl -sS --max-time 20 -o "$BODY" -w '%{http_code}' "$1" 2>/dev/null || true)
}

post() {
  CODE=$(curl -sS --max-time 20 -o "$BODY" -w '%{http_code}' -X POST "$1" \
    -H 'Content-Type: application/json' -d "$2" 2>/dev/null || true)
}

expect() {
  local name="$1" expected="$2"
  if [ "$CODE" = "$expected" ]; then
    echo "PASS  $name ($CODE)"
    PASS=$((PASS + 1))
  else
    echo "FAIL  $name (esperado $expected, obtido $CODE)"
    sed -n '1,3p' "$BODY"
    FAIL=$((FAIL + 1))
  fi
}

expect_contains() {
  local name="$1" pattern="$2"
  if grep -q "$pattern" "$BODY"; then
    echo "PASS  $name"
    PASS=$((PASS + 1))
  else
    echo "FAIL  $name (corpo sem '$pattern')"
    sed -n '1,3p' "$BODY"
    FAIL=$((FAIL + 1))
  fi
}

get "$CATALOGO_URL/produtos"
expect "catalogo /produtos" 200
expect_contains "catálogo tem produto seed" "Notebook"

get "$PEDIDO_URL/pedidos"
expect "pedido /pedidos" 200

post "$PEDIDO_URL/pedidos" '{"produtoId":2,"quantidade":3}'
expect "POST /pedidos válido" 200
expect_contains "total calculado" '"total":240'

post "$PEDIDO_URL/pedidos" '{"produtoId":2}'
expect "quantidade faltante" 400
expect_contains "mensagem do campo quantidade" '"quantidade"'

post "$PEDIDO_URL/pedidos" '{"produtoId":2,"quantidade":0}'
expect "quantidade zero" 400

post "$PEDIDO_URL/pedidos" '{"produtoId":99,"quantidade":1}'
expect "produto inexistente" 404

get "$CATALOGO_URL/produtos/abc"
expect "catálogo id não numérico" 400

echo
echo "Resumo: $PASS passaram, $FAIL falharam."
[ "$FAIL" -eq 0 ]