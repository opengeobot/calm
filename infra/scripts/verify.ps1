$ErrorActionPreference = "Stop"
$baseUrl = if ($env:BACKEND_BASE_URL) { $env:BACKEND_BASE_URL } else { "http://localhost:8080" }

Write-Host "[verify] health"
for ($i = 0; $i -lt 40; $i++) {
  try {
    Invoke-RestMethod -Uri "$baseUrl/api/v1/health" -Method Get | Out-Null
    break
  } catch {
    Start-Sleep -Seconds 2
  }
}

Write-Host "[verify] create high risk job"
$highJob = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"HIGH","orgCode":"FIN","inputPayload":"{\"alert\":\"null_columns\"}"}'

if ($highJob.status -ne "PENDING_APPROVAL") {
  throw "High risk job should be pending approval."
}

$highJobCode = $highJob.jobCode
Write-Host "[verify] run high risk job before approval should fail"
try {
  Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$highJobCode/run" `
    -Method Post `
    -Headers @{ "X-Role" = "OPERATOR" } `
    -ContentType "application/json" `
    -Body '{"rule":"null_check","dataset":"customer_profile","action":"repair","toolCode":"data_quality_tool"}' | Out-Null
  throw "High risk run should have failed before approval."
} catch {
  if ($_.Exception.Message -notmatch "APPROVAL_REQUIRED|409") {
    throw
  }
}

Write-Host "[verify] approve high risk job"
Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$highJobCode/approve" `
  -Method Post `
  -Headers @{ "X-Role" = "REVIEWER" } `
  -ContentType "application/json" `
  -Body '{"approver":"reviewer","status":"APPROVED","reason":"verify"}' | Out-Null

Write-Host "[verify] create low risk job"
$job = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"OPS","inputPayload":"{\"alert\":\"null_columns\"}"}'

if (-not $job.jobCode) {
  throw "Failed to create OPC job."
}
$jobCode = $job.jobCode
Write-Host "[verify] run job $jobCode"

Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$jobCode/run" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"rule":"null_check","dataset":"customer_profile","action":"repair","toolCode":"data_quality_tool"}' | Out-Null

Write-Host "[verify] create another low risk job for reuse metrics"
$job2 = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"SALES","inputPayload":"{\"alert\":\"null_columns\"}"}'

if (-not $job2.jobCode) {
  throw "Failed to create second OPC job."
}
$jobCode2 = $job2.jobCode
Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$jobCode2/run" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"rule":"null_check","dataset":"customer_profile","action":"repair","toolCode":"data_quality_tool"}' | Out-Null

$evidence = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$jobCode/evidence" -Method Get
if ($evidence.Count -lt 1) {
  throw "Evidence is empty."
}

$evaluation = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$jobCode/evaluation" -Method Get
if ($evaluation.Count -lt 1) {
  throw "Evaluation is empty."
}

Write-Host "[verify] rollback data quality fix"
$rollbackJob = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","inputPayload":"{\"intent\":\"rollback_quality_fix\"}"}'

if (-not $rollbackJob.jobCode) {
  throw "Failed to create rollback job."
}
$rollbackJobCode = $rollbackJob.jobCode
Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$rollbackJobCode/run" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body (@{
    rule = "null_check"
    dataset = "customer_profile"
    action = "rollback"
    toolCode = "data_quality_tool"
    targetColumn = "mobile"
    rollbackTargetJobCode = $jobCode
  } | ConvertTo-Json) | Out-Null

$rollbackEvaluation = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$rollbackJobCode/evaluation" -Method Get
if ($rollbackEvaluation.Count -lt 1) {
  throw "Rollback evaluation is empty."
}

Write-Host "[verify] create sql governance job"
$sqlJob = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"packCode":"sql-governance","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"OPS","inputPayload":"{\"intent\":\"count_customers\"}"}'

if (-not $sqlJob.jobCode) {
  throw "Failed to create SQL governance job."
}
$sqlJobCode = $sqlJob.jobCode
Write-Host "[verify] run sql governance job $sqlJobCode"
Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$sqlJobCode/run" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"dataset":"customer_profile","rule":"sql_select","action":"query","toolCode":"sql_tool","sql":"SELECT COUNT(*) AS cnt FROM customer_profile","limit":50}' | Out-Null

$sqlEvaluation = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$sqlJobCode/evaluation" -Method Get
if ($sqlEvaluation.Count -lt 1) {
  throw "SQL evaluation is empty."
}

Write-Host "[verify] sql tool should deny mutating sql"
$sqlBadJob = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"packCode":"sql-governance","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"FIN","inputPayload":"{\"intent\":\"bad_sql\"}"}'

if (-not $sqlBadJob.jobCode) {
  throw "Failed to create SQL bad job."
}
$sqlBadJobCode = $sqlBadJob.jobCode
$sqlBadResult = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$sqlBadJobCode/run" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"dataset":"customer_profile","rule":"sql_update","action":"query","toolCode":"sql_tool","sql":"UPDATE customer_profile SET age=99","limit":50}'
if ($sqlBadResult.status -ne "FAILED") {
  throw "SQL mutating statement should be denied and fail."
}

Write-Host "[verify] create metadata ingest job"
$metaJob = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"packCode":"metadata-ingest","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"DATA","inputPayload":"{\"intent\":\"describe_table\"}"}'

if (-not $metaJob.jobCode) {
  throw "Failed to create metadata ingest job."
}
$metaJobCode = $metaJob.jobCode
Write-Host "[verify] run metadata ingest job $metaJobCode"
Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$metaJobCode/run" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"dataset":"customer_profile","rule":"describe","action":"describe","toolCode":"metadata_tool"}' | Out-Null

$metaEvaluation = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$metaJobCode/evaluation" -Method Get
if ($metaEvaluation.Count -lt 1) {
  throw "Metadata evaluation is empty."
}

Write-Host "[verify] metadata tool should fail on missing table"
$metaBadJob = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"packCode":"metadata-ingest","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"DATA","inputPayload":"{\"intent\":\"missing_table\"}"}'

if (-not $metaBadJob.jobCode) {
  throw "Failed to create metadata bad job."
}
$metaBadJobCode = $metaBadJob.jobCode
$metaBadResult = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$metaBadJobCode/run" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"dataset":"table_not_exists","rule":"describe","action":"describe","toolCode":"metadata_tool"}'
if ($metaBadResult.status -ne "FAILED") {
  throw "Metadata missing table should fail."
}

Write-Host "[verify] success"
