#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BACKEND_BASE_URL:-http://localhost:8080}"

echo "[verify] health"
curl -fsS "${BASE_URL}/api/v1/health" >/dev/null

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
  -d '{"rule":"null_check","dataset":"customer_profile","action":"repair"}' >/dev/null

echo "[verify] check evidence"
count=$(curl -fsS "${BASE_URL}/api/v1/opc/jobs/${job_code}/evidence" | grep -o "step_name" | wc -l | tr -d ' ')
if [[ "${count}" -lt 1 ]]; then
  echo "[verify] no evidence found"
  exit 1
fi

echo "[verify] check evaluation"
curl -fsS "${BASE_URL}/api/v1/opc/jobs/${job_code}/evaluation" | grep -q "success_rate"

echo "[verify] success"

