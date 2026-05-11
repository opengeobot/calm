#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BACKEND_BASE_URL:-http://localhost:8080}"

cleanup() {
  curl -fsS -X POST "${BASE_URL}/api/v1/configs" \
    -H "Content-Type: application/json" \
    -H "X-Role: ADMIN" \
    -d '{"configGroup":"phase4","configKey":"enforceMarketplacePacks","configValue":"false","env":"dev","tenantId":"default","updatedBy":"verify"}' >/dev/null || true
}
trap cleanup EXIT

echo "[verify_phase4] wait backend health..."
for i in {1..40}; do
  if curl -fsS "${BASE_URL}/api/v1/health" >/dev/null; then
    break
  fi
  sleep 2
done

echo "[verify_phase4] marketplace seed items"
curl -fsS "${BASE_URL}/api/v1/market/items?limit=50" | grep -q "tool:sql_tool"
curl -fsS "${BASE_URL}/api/v1/market/items?limit=50" | grep -q "pack:data-quality-fix"

echo "[verify_phase4] enable pack enforcement"
curl -fsS -X POST "${BASE_URL}/api/v1/configs" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"configGroup":"phase4","configKey":"enforceMarketplacePacks","configValue":"true","env":"dev","tenantId":"default","updatedBy":"verify"}' >/dev/null

echo "[verify_phase4] publish tool release"
curl -fsS -X POST "${BASE_URL}/api/v1/market/items/tool:sql_tool/releases" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"manifest":{"kind":"TOOL","toolCode":"sql_tool"},"artifacts":{"type":"builtin"},"status":"PUBLISHED","hash":"sha256:sqltool","signature":"sig-sqltool"}' >/dev/null

echo "[verify_phase4] publish pack release with dependency"
curl -fsS -X POST "${BASE_URL}/api/v1/market/items/pack:data-quality-fix/releases" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"version":"v1.0.0","manifest":{"kind":"CAPABILITY_PACK","packCode":"data-quality-fix","dependencies":{"tools":["sql_tool"]}},"artifacts":{"type":"builtin"},"status":"PUBLISHED","hash":"sha256:pack100","signature":"sig-pack100"}' >/dev/null

echo "[verify_phase4] install/uninstall tool"
curl -fsS -X POST "${BASE_URL}/api/v1/market/install" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"tool:sql_tool","orgCode":"QA"}' >/dev/null
curl -fsS "${BASE_URL}/api/v1/market/installs?orgCode=QA&limit=20" | grep -q "tool:sql_tool"

curl -fsS -X POST "${BASE_URL}/api/v1/market/uninstall" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"tool:sql_tool","orgCode":"QA"}' >/dev/null
curl -fsS "${BASE_URL}/api/v1/market/installs?orgCode=QA&limit=20" | grep -q "UNINSTALLED"

echo "[verify_phase4] install pack should fail due to dependency"
curl -sS -X POST "${BASE_URL}/api/v1/market/install" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"pack:data-quality-fix","orgCode":"QA","version":"v1.0.0"}' | grep -q '"code":"FORBIDDEN"'
curl -fsS "${BASE_URL}/api/v1/phase3/actions" | grep -q "Marketplace install failed: pack:data-quality-fix@QA"

echo "[verify_phase4] install tool and pack"
curl -fsS -X POST "${BASE_URL}/api/v1/market/install" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"tool:sql_tool","orgCode":"QA"}' >/dev/null
curl -fsS -X POST "${BASE_URL}/api/v1/market/install" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"pack:data-quality-fix","orgCode":"QA","version":"v1.0.0"}' >/dev/null
curl -fsS "${BASE_URL}/api/v1/market/installs?orgCode=QA&limit=50" | grep -q "pack:data-quality-fix"

echo "[verify_phase4] pack install gate for opc create"
job_create_resp=$(curl -sS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"QA","inputPayload":"{\"intent\":\"phase4-pack-gate\"}"}')
echo "${job_create_resp}" | grep -q '"jobCode"'

curl -fsS -X POST "${BASE_URL}/api/v1/market/uninstall" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"pack:data-quality-fix","orgCode":"QA"}' >/dev/null
curl -sS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"QA","inputPayload":"{\"intent\":\"phase4-pack-gate\"}"}' | grep -q '"code":"FORBIDDEN"'

curl -fsS -X POST "${BASE_URL}/api/v1/market/install" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"pack:data-quality-fix","orgCode":"QA","version":"v1.0.0"}' >/dev/null

echo "[verify_phase4] pack upgrade and rollback"
curl -fsS -X POST "${BASE_URL}/api/v1/market/items/pack:data-quality-fix/releases" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"version":"v1.0.1","manifest":{"kind":"CAPABILITY_PACK","packCode":"data-quality-fix","dependencies":{"tools":["sql_tool"]}},"artifacts":{"type":"builtin"},"status":"PUBLISHED","hash":"sha256:pack101","signature":"sig-pack101"}' >/dev/null
curl -fsS -X POST "${BASE_URL}/api/v1/market/install" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"pack:data-quality-fix","orgCode":"QA","version":"v1.0.1"}' >/dev/null
curl -fsS -X POST "${BASE_URL}/api/v1/market/rollback" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"pack:data-quality-fix","orgCode":"QA"}' >/dev/null
curl -fsS "${BASE_URL}/api/v1/market/installs?orgCode=QA&limit=50" | grep -q '"item_code":"pack:data-quality-fix".*"installed_version":"v1.0.0"'

echo "[verify_phase4] tool disabled gate"
curl -fsS "${BASE_URL}/api/v1/tools" | grep -q "sql_tool"
curl -fsS -X POST "${BASE_URL}/api/v1/market/items/pack:sql-governance/releases" \
  -H "Content-Type: application/json" \
  -H "X-Role: ADMIN" \
  -d '{"version":"v1.0.0","manifest":{"kind":"CAPABILITY_PACK","packCode":"sql-governance","dependencies":{"tools":["sql_tool"]}},"artifacts":{"type":"builtin"},"status":"PUBLISHED","hash":"sha256:sqlpack100","signature":"sig-sqlpack100"}' >/dev/null
curl -fsS -X POST "${BASE_URL}/api/v1/market/install" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"pack:sql-governance","orgCode":"QA","version":"v1.0.0"}' >/dev/null
job_code=$(curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"packCode":"sql-governance","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"QA","inputPayload":"{\"intent\":\"phase4-gate\"}"}' | sed -n 's/.*"jobCode":"\([^"]*\)".*/\1/p')
test -n "${job_code}"
curl -fsS -X POST "${BASE_URL}/api/v1/market/uninstall" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"tool:sql_tool","orgCode":"QA"}' >/dev/null
curl -sS -X POST "${BASE_URL}/api/v1/opc/jobs/${job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"dataset":"customer_profile","rule":"sql_readonly","action":"query","toolCode":"sql_tool","sql":"SELECT 1","limit":1}' | grep -q '"code":"FORBIDDEN"'

echo "[verify_phase4] re-install tool and run"
curl -fsS -X POST "${BASE_URL}/api/v1/market/install" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"itemCode":"tool:sql_tool","orgCode":"QA"}' >/dev/null
curl -fsS "${BASE_URL}/api/v1/tools" | grep -q '"tool_code":"sql_tool".*"enabled":true'

curl -fsS -X POST "${BASE_URL}/api/v1/opc/jobs/${job_code}/run" \
  -H "Content-Type: application/json" \
  -H "X-Role: OPERATOR" \
  -d '{"dataset":"customer_profile","rule":"sql_readonly","action":"query","toolCode":"sql_tool","sql":"SELECT 1","limit":1}' | grep -Eq '"status":"(DONE|FAILED)".*"result":\{.*"status":"SUCCESS"'

echo "[verify_phase4] success"
