$ErrorActionPreference = "Stop"
$baseUrl = if ($env:BACKEND_BASE_URL) { $env:BACKEND_BASE_URL } else { "http://localhost:8080" }

Write-Host "[init] wait backend health..."
for ($i = 0; $i -lt 40; $i++) {
  try {
    Invoke-RestMethod -Uri "$baseUrl/api/v1/health" -Method Get | Out-Null
    break
  } catch {
    Start-Sleep -Seconds 3
  }
}

Write-Host "[init] seed dictionary entry..."
Invoke-RestMethod -Uri "$baseUrl/api/v1/dictionary" `
  -Method Post `
  -Headers @{ "X-Role" = "ADMIN" } `
  -ContentType "application/json" `
  -Body '{"dictType":"event_code","dictKey":"OPC_RUN","dictValue":"OPC执行","locale":"zh-CN"}' | Out-Null

Write-Host "[init] seed system config..."
Invoke-RestMethod -Uri "$baseUrl/api/v1/configs" `
  -Method Post `
  -Headers @{ "X-Role" = "ADMIN" } `
  -ContentType "application/json" `
  -Body '{"configGroup":"opc","configKey":"autoApprovalLowRisk","configValue":"true","env":"dev","tenantId":"default","updatedBy":"init-script"}' | Out-Null

Write-Host "[init] create capability pack..."
try {
  Invoke-RestMethod -Uri "$baseUrl/api/v1/packs" `
    -Method Post `
    -Headers @{ "X-Role" = "ADMIN" } `
    -ContentType "application/json" `
    -Body '{"packCode":"data-quality-fix","version":"v1.0.1","status":"draft","grayPercent":0,"description":"seed by init script"}' | Out-Null
} catch {
  Write-Host "[init] capability pack may already exist, skip."
}

try {
  Invoke-RestMethod -Uri "$baseUrl/api/v1/packs" `
    -Method Post `
    -Headers @{ "X-Role" = "ADMIN" } `
    -ContentType "application/json" `
    -Body '{"packCode":"sql-governance","version":"v1.0.1","status":"draft","grayPercent":0,"description":"seed by init script"}' | Out-Null
} catch {
  Write-Host "[init] capability pack may already exist, skip."
}

try {
  Invoke-RestMethod -Uri "$baseUrl/api/v1/packs" `
    -Method Post `
    -Headers @{ "X-Role" = "ADMIN" } `
    -ContentType "application/json" `
    -Body '{"packCode":"metadata-ingest","version":"v1.0.1","status":"draft","grayPercent":0,"description":"seed by init script"}' | Out-Null
} catch {
  Write-Host "[init] capability pack may already exist, skip."
}

Write-Host "[init] done"
