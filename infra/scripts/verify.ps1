$ErrorActionPreference = "Stop"
$baseUrl = if ($env:BACKEND_BASE_URL) { $env:BACKEND_BASE_URL } else { "http://localhost:8080" }

Write-Host "[verify] health"
Invoke-RestMethod -Uri "$baseUrl/api/v1/health" -Method Get | Out-Null

Write-Host "[verify] create high risk job"
$highJob = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs" `
  -Method Post `
  -Headers @{ "X-Role" = "OPERATOR" } `
  -ContentType "application/json" `
  -Body '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"HIGH","inputPayload":"{\"alert\":\"null_columns\"}"}'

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
  -Body '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","inputPayload":"{\"alert\":\"null_columns\"}"}'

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

$evidence = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$jobCode/evidence" -Method Get
if ($evidence.Count -lt 1) {
  throw "Evidence is empty."
}

$evaluation = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$jobCode/evaluation" -Method Get
if ($evaluation.Count -lt 1) {
  throw "Evaluation is empty."
}

Write-Host "[verify] success"

