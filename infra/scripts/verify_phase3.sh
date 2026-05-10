#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BACKEND_BASE_URL:-http://localhost:8080}"

echo "[verify_phase3] health"
curl -fsS "${BASE_URL}/api/v1/health" >/dev/null

echo "[verify_phase3] upsert ontology type"
curl -fsS -X POST "${BASE_URL}/api/v1/ontology/types" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"typeCode":"dataset","displayName":"数据集","description":"数据集/表","status":"ACTIVE"}' >/dev/null

echo "[verify_phase3] upsert entities"
curl -fsS -X POST "${BASE_URL}/api/v1/ontology/entities" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"entityCode":"dataset:customer_profile","typeCode":"dataset","name":"customer_profile","attributes":{"kind":"table","schema":"calm_app"},"source":"verify"}' >/dev/null

curl -fsS -X POST "${BASE_URL}/api/v1/ontology/entities" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"entityCode":"metric:customer_profile_null_rate","typeCode":"metric","name":"customer_profile.mobile_null_rate","attributes":{"dataset":"customer_profile","column":"mobile"},"source":"verify"}' >/dev/null

echo "[verify_phase3] upsert relation"
curl -fsS -X POST "${BASE_URL}/api/v1/graph/relations" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"fromEntityCode":"dataset:customer_profile","toEntityCode":"metric:customer_profile_null_rate","relationType":"HAS_METRIC","weight":1.0,"evidence":{"source":"verify"}}' >/dev/null

echo "[verify_phase3] query neighbors"
curl -fsS "${BASE_URL}/api/v1/graph/neighbors/dataset:customer_profile?limit=10" | grep -q "metric:customer_profile_null_rate"

echo "[verify_phase3] graph recall api"
curl -fsS "${BASE_URL}/api/v1/graph/recall?dataset=customer_profile&packCode=data-quality-fix&packVersion=v1.0.0&toolCode=data_quality_tool&limit=10" | grep -q "dataset:customer_profile"

echo "[verify_phase3] success"
