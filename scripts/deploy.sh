#!/usr/bin/env bash
# Dispara deploy manual nos dois serviços. Exige `render login` e o CLI do Render.
# Uso: ./scripts/deploy.sh [commit-full]
set -euo pipefail

CATALOGO_ID="${CATALOGO_ID:-srv-dcjm30qfngtc73earmi0}"
PEDIDO_ID="${PEDIDO_ID:-srv-dcjm32s0916s73bah1ug}"
COMMIT="${1:-$(git rev-parse HEAD)}"

echo "Deployando catalogo-service ($CATALOGO_ID) em $COMMIT"
render deploys create "$CATALOGO_ID" --commit "$COMMIT" --wait --confirm

echo "Deployando pedido-service ($PEDIDO_ID) em $COMMIT"
render deploys create "$PEDIDO_ID" --commit "$COMMIT" --wait --confirm

echo "Concluído. Rode ./scripts/warm.sh e ./scripts/smoke.sh."