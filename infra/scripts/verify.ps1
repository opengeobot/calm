$ErrorActionPreference = "Stop"
$baseUrl = if ($env:BACKEND_BASE_URL) { $env:BACKEND_BASE_URL } else { "http://localhost:8080" }

Write-Host "[verify] health"
Invoke-RestMethod -Uri "$baseUrl/api/v1/health" -Method Get | Out-Null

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
  -Body '{"rule":"null_check","dataset":"customer_profile","action":"repair"}' | Out-Null

$evidence = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$jobCode/evidence" -Method Get
if ($evidence.Count -lt 1) {
  throw "Evidence is empty."
}

$evaluation = Invoke-RestMethod -Uri "$baseUrl/api/v1/opc/jobs/$jobCode/evaluation" -Method Get
if ($evaluation.Count -lt 1) {
  throw "Evaluation is empty."
}

Write-Host "[verify] success"

