#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BACKEND_BASE_URL:-http://localhost:8080}"

echo "[verify_phase3] wait backend health..."
for i in {1..40}; do
  if curl -fsS "${BASE_URL}/api/v1/health" >/dev/null; then
    break
  fi
  sleep 2
done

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

echo "[verify_phase3] impact analysis"
curl -fsS "${BASE_URL}/api/v1/graph/impact/dataset:customer_profile?depth=2&direction=BOTH&limit=200" | grep -q "metric:customer_profile.mobile.null_rate"

echo "[verify_phase3] sql lineage distillation"
sql_lineage_job_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"sql-governance","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"DATA","inputPayload":"{\"intent\":\"lineage\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')

curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${sql_lineage_job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"dataset":"customer_orders","rule":"sql_lineage","action":"query","toolCode":"sql_tool","sql":"SELECT o.order_id, c.name FROM customer_orders o JOIN customer_profile c ON c.customer_id = o.customer_id","limit":50}' >/dev/null

curl -fsS "${BASE_URL}/api/v1/graph/impact/dataset:customer_profile?depth=3&direction=IN&relationTypes=DEPENDS_ON&limit=500" | grep -q "dataset:customer_orders"

echo "[verify_phase3] autonomy action created"
curl -fsS "${BASE_URL}/api/v1/phase3/actions" | grep -q "AUTO-P3-LINEAGE"

echo "[verify_phase3] autonomy impact report + remediation job"
curl -fsS "${BASE_URL}/api/v1/memory/search?keyword=AUTO-IMPACT-${sql_lineage_job_code}&limit=5" | grep -q "AUTO-IMPACT-${sql_lineage_job_code}"
curl -fsS "${BASE_URL}/api/v1/opc/jobs" | grep -q "AUTO-REMEDIATE-${sql_lineage_job_code}"
curl -fsS "${BASE_URL}/api/v1/phase3/actions" | grep -q "impact=AUTO-IMPACT-${sql_lineage_job_code}"
curl -fsS "${BASE_URL}/api/v1/opc/jobs" | grep -q "AUTO-REMEDIATE-${sql_lineage_job_code}.*DONE"
curl -fsS "${BASE_URL}/api/v1/phase3/actions" | grep -q "AUTO-P3-LINEAGE-${sql_lineage_job_code}.*DONE"

echo "[verify_phase3] cross-dept chain + reuse recommendation"
ops_job_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"OPS","inputPayload":"{\"intent\":\"dq\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')

curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${ops_job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"dataset":"customer_profile","rule":"null_check","action":"repair","toolCode":"data_quality_tool","chainMode":"cross_dept","targetColumn":"mobile"}' >/dev/null

curl -fsS "${BASE_URL}/api/v1/phase3/recommendations/reuse?days=28&limit=10" | grep -q "data-quality-fix"

echo "[verify_phase3] monthly review generation"
review_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/phase3/review/monthly?days=28" \
  -H "X-Role: ADMIN" | sed -n 's/.*"reportCode":"\([^"]*\)".*/\1/p')
test -n "${review_code}"
curl -fsS "${BASE_URL}/api/v1/phase3/review/reports?limit=5" | grep -q "${review_code}"

echo "[verify_phase3] phase3 readiness should be true"
curl -fsS "${BASE_URL}/api/v1/phase3/readiness" | grep -q "\"phase3Ready\":true"

echo "[verify_phase3] success"
