#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BACKEND_BASE_URL:-http://localhost:8080}"

echo "[verify] wait backend health..."
for i in {1..40}; do
  if curl -fsS "${BASE_URL}/api/v1/health" >/dev/null; then
    break
  fi
  sleep 2
done

echo "[verify] create high risk job"
high_job_response=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"HIGH","orgCode":"FIN","inputPayload":"{\"alert\":\"null_columns\"}"}')
high_job_code=$(echo "${high_job_response}" | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')
high_job_status=$(echo "${high_job_response}" | sed -n 's/.*"status":"\([^"]*\)".*/\1/p')
if [[ "${high_job_status}" != "PENDING_APPROVAL" ]]; then
  echo "[verify] high risk job should be PENDING_APPROVAL"
  exit 1
fi

echo "[verify] run high risk before approval should fail"
if curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${high_job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"rule":"null_check","dataset":"customer_profile","action":"repair","toolCode":"data_quality_tool"}' >/dev/null; then
  echo "[verify] high risk run unexpectedly succeeded"
  exit 1
fi

echo "[verify] approve high risk job"
curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${high_job_code}/approve" \
  -H "Content-Type: application/json" \
  -H "X-Role: REVIEWER" \
  -d '{"approver":"reviewer","status":"APPROVED","reason":"verify"}' >/dev/null

echo "[verify] create low risk job"
job_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"OPS","inputPayload":"{\"alert\":\"null_columns\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')

if [[ -z "${job_code}" ]]; then
  echo "[verify] failed to parse jobCode"
  exit 1
fi

echo "[verify] run job ${job_code}"
curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"rule":"null_check","dataset":"customer_profile","action":"repair","toolCode":"data_quality_tool"}' >/dev/null

echo "[verify] create another low risk job for reuse metrics"
job_code2=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"SALES","inputPayload":"{\"alert\":\"null_columns\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')
curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${job_code2}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"rule":"null_check","dataset":"customer_profile","action":"repair","toolCode":"data_quality_tool"}' >/dev/null

echo "[verify] check evidence"
count=$(curl -fsS "${BASE_URL}/api/v1/opc/jobs/${job_code}/evidence" | grep -o "step_name" | wc -l | tr -d ' ')
if [[ "${count}" -lt 1 ]]; then
  echo "[verify] no evidence found"
  exit 1
fi

echo "[verify] check evaluation"
curl -fsS "${BASE_URL}/api/v1/opc/jobs/${job_code}/evaluation" | grep -q "success_rate"

echo "[verify] rollback data quality fix for job ${job_code}"
rollback_job_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","inputPayload":"{\"intent\":\"rollback_quality_fix\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')

if [[ -z "${rollback_job_code}" ]]; then
  echo "[verify] failed to parse rollback jobCode"
  exit 1
fi

curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${rollback_job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d "{\"rule\":\"null_check\",\"dataset\":\"customer_profile\",\"action\":\"rollback\",\"toolCode\":\"data_quality_tool\",\"targetColumn\":\"mobile\",\"rollbackTargetJobCode\":\"${job_code}\"}" >/dev/null

curl -fsS "${BASE_URL}/api/v1/opc/jobs/${rollback_job_code}/evaluation" | grep -q "success_rate"

echo "[verify] create sql governance job"
sql_job_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"sql-governance","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"OPS","inputPayload":"{\"intent\":\"count_customers\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')

if [[ -z "${sql_job_code}" ]]; then
  echo "[verify] failed to parse sql jobCode"
  exit 1
fi

echo "[verify] run sql governance job ${sql_job_code}"
curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${sql_job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"dataset":"customer_profile","rule":"sql_select","action":"query","toolCode":"sql_tool","sql":"SELECT COUNT(*) AS cnt FROM customer_profile","limit":50}' >/dev/null

echo "[verify] check sql evaluation"
curl -fsS "${BASE_URL}/api/v1/opc/jobs/${sql_job_code}/evaluation" | grep -q "success_rate"

echo "[verify] sql tool should deny mutating sql"
sql_bad_job_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"sql-governance","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"FIN","inputPayload":"{\"intent\":\"bad_sql\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')

sql_bad_result=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${sql_bad_job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"dataset":"customer_profile","rule":"sql_update","action":"query","toolCode":"sql_tool","sql":"UPDATE customer_profile SET age=99","limit":50}')
sql_bad_status=$(echo "${sql_bad_result}" | sed -n 's/.*"status":"\([^"]*\)".*/\1/p')
if [[ "${sql_bad_status}" != "FAILED" ]]; then
  echo "[verify] sql mutating should be denied and fail"
  exit 1
fi

echo "[verify] create metadata ingest job"
meta_job_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"metadata-ingest","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"DATA","inputPayload":"{\"intent\":\"describe_table\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')

if [[ -z "${meta_job_code}" ]]; then
  echo "[verify] failed to parse metadata jobCode"
  exit 1
fi

echo "[verify] run metadata ingest job ${meta_job_code}"
curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${meta_job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"dataset":"customer_profile","rule":"describe","action":"describe","toolCode":"metadata_tool"}' >/dev/null

echo "[verify] check metadata evaluation"
curl -fsS "${BASE_URL}/api/v1/opc/jobs/${meta_job_code}/evaluation" | grep -q "success_rate"

echo "[verify] metadata tool should fail on missing table"
meta_bad_job_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"metadata-ingest","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"DATA","inputPayload":"{\"intent\":\"missing_table\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')
meta_bad_result=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${meta_bad_job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"dataset":"table_not_exists","rule":"describe","action":"describe","toolCode":"metadata_tool"}')
meta_bad_status=$(echo "${meta_bad_result}" | sed -n 's/.*"status":"\([^"]*\)".*/\1/p')
if [[ "${meta_bad_status}" != "FAILED" ]]; then
  echo "[verify] metadata on missing table should fail"
  exit 1
fi

echo "[verify] success"
