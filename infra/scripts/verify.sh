#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BACKEND_BASE_URL:-http://localhost:8080}"

echo "[verify] health"
curl -fsS "${BASE_URL}/api/v1/health" >/dev/null

echo "[verify] create high risk job"
high_job_response=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"HIGH","inputPayload":"{\"alert\":\"null_columns\"}"}')
high_job_code=$(echo "${high_job_response}" | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')
high_job_status=$(echo "${high_job_response}" | sed -n 's/.*"status":"\([^"]*\)".*/\1/p')
if [[ "${high_job_status}" != "PENDING_APPROVAL" ]]; then
  echo "[verify] high risk job should be PENDING_APPROVAL"
  exit 1
fi

echo "[verify] run high risk before approval should fail"
if curl -sS -X POST "${BASE_URL}/api/v1/opc/jobs/${high_job_code}/run" \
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
  -d '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","inputPayload":"{\"alert\":\"null_columns\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')

if [[ -z "${job_code}" ]]; then
  echo "[verify] failed to parse jobCode"
  exit 1
fi

echo "[verify] run job ${job_code}"
curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${job_code}/run" \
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

echo "[verify] success"

