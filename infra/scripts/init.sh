#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BACKEND_BASE_URL:-http://localhost:8080}"

echo "[init] wait backend health..."
for i in {1..40}; do
  if curl -fsS "${BASE_URL}/api/v1/health" >/dev/null; then
    break
  fi
  sleep 3
done

echo "[init] seed dictionary entry..."
curl -fsS -X POST "${BASE_URL}/api/v1/dictionary" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"dictType":"event_code","dictKey":"OPC_RUN","dictValue":"OPC执行","locale":"zh-CN"}' >/dev/null

echo "[init] seed system config..."
curl -fsS -X POST "${BASE_URL}/api/v1/configs" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"configGroup":"opc","configKey":"autoApprovalLowRisk","configValue":"true","env":"dev","tenantId":"default","updatedBy":"init-script"}' >/dev/null

echo "[init] create capability pack..."
curl -fsS -X POST "${BASE_URL}/api/v1/packs" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"packCode":"data-quality-fix","version":"v1.0.1","status":"draft","grayPercent":0,"description":"seed by init script"}' >/dev/null || \
  echo "[init] capability pack may already exist, skip."

curl -fsS -X POST "${BASE_URL}/api/v1/packs" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"packCode":"sql-governance","version":"v1.0.1","status":"draft","grayPercent":0,"description":"seed by init script"}' >/dev/null || \
  echo "[init] capability pack may already exist, skip."

curl -fsS -X POST "${BASE_URL}/api/v1/packs" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"packCode":"metadata-ingest","version":"v1.0.1","status":"draft","grayPercent":0,"description":"seed by init script"}' >/dev/null || \
  echo "[init] capability pack may already exist, skip."

echo "[init] done"
