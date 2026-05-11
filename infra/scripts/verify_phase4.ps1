$ErrorActionPreference = "Stop"
$baseUrl = if ($env:BACKEND_BASE_URL) { $env:BACKEND_BASE_URL } else { "http://localhost:8080" }

function Invoke-JsonRequest {
  param(
    [Parameter(Mandatory = $true)][string]$Method,
    [Parameter(Mandatory = $true)][string]$Path,
    [Parameter(Mandatory = $false)][string]$Role = "OPERATOR",
    [Parameter(Mandatory = $false)][string]$BodyJson = "{}"
  )
  return Invoke-RestMethod -Uri "$baseUrl$Path" `
    -Method $Method `
    -Headers @{ "X-Role" = $Role } `
    -ContentType "application/json" `
    -Body $BodyJson
}

function Ensure-Config {
  param([string]$Value)
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/configs" -Role "ADMIN" `
    -BodyJson (@{
      configGroup = "phase4"
      configKey = "enforceMarketplacePacks"
      configValue = $Value
      env = "dev"
      tenantId = "default"
      updatedBy = "verify"
    } | ConvertTo-Json -Compress) | Out-Null
}

try {
  Write-Host "[verify_phase4] wait backend health..."
  for ($i = 0; $i -lt 40; $i++) {
    try {
      Invoke-RestMethod -Uri "$baseUrl/api/v1/health" -Method Get | Out-Null
      break
    } catch {
      Start-Sleep -Seconds 2
    }
  }

  Write-Host "[verify_phase4] marketplace seed items"
  $items = Invoke-RestMethod -Uri "$baseUrl/api/v1/market/items?limit=50" -Method Get
  if (-not ($items | Where-Object { $_.item_code -eq "tool:sql_tool" })) {
    throw "Missing seed item: tool:sql_tool"
  }
  if (-not ($items | Where-Object { $_.item_code -eq "pack:data-quality-fix" })) {
    throw "Missing seed item: pack:data-quality-fix"
  }

  Write-Host "[verify_phase4] enable pack enforcement"
  Ensure-Config -Value "true"

  Write-Host "[verify_phase4] publish tool release"
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/items/tool:sql_tool/releases" -Role "ADMIN" `
    -BodyJson '{"manifest":{"kind":"TOOL","toolCode":"sql_tool"},"artifacts":{"type":"builtin"},"status":"PUBLISHED","hash":"sha256:sqltool","signature":"sig-sqltool"}' | Out-Null

  Write-Host "[verify_phase4] publish pack release with dependency"
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/items/pack:data-quality-fix/releases" -Role "ADMIN" `
    -BodyJson '{"version":"v1.0.0","manifest":{"kind":"CAPABILITY_PACK","packCode":"data-quality-fix","dependencies":{"tools":["sql_tool"]}},"artifacts":{"type":"builtin"},"status":"PUBLISHED","hash":"sha256:pack100","signature":"sig-pack100"}' | Out-Null

  Write-Host "[verify_phase4] install/uninstall tool"
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/install" `
    -BodyJson '{"itemCode":"tool:sql_tool","orgCode":"QA"}' | Out-Null
  $installs = Invoke-RestMethod -Uri "$baseUrl/api/v1/market/installs?orgCode=QA&limit=20" -Method Get
  if (-not ($installs | Where-Object { $_.item_code -eq "tool:sql_tool" })) {
    throw "Tool install missing"
  }

  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/uninstall" `
    -BodyJson '{"itemCode":"tool:sql_tool","orgCode":"QA"}' | Out-Null
  $installsAfterUninstall = Invoke-RestMethod -Uri "$baseUrl/api/v1/market/installs?orgCode=QA&limit=20" -Method Get
  if (-not ($installsAfterUninstall | Where-Object { $_.item_code -eq "tool:sql_tool" -and $_.status -eq "UNINSTALLED" })) {
    throw "Tool uninstall status missing"
  }

  Write-Host "[verify_phase4] install pack should fail due to dependency"
  try {
    Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/install" `
      -BodyJson '{"itemCode":"pack:data-quality-fix","orgCode":"QA","version":"v1.0.0"}' | Out-Null
    throw "Pack install should fail when dependency tool disabled"
  } catch {
    if ($_.Exception.Message -notmatch "FORBIDDEN|403") {
      throw
    }
  }

  $phase3Actions = Invoke-RestMethod -Uri "$baseUrl/api/v1/phase3/actions" -Method Get
  if (-not ($phase3Actions | Where-Object { $_.title -like "*pack:data-quality-fix@QA*" })) {
    throw "Missing phase3 action item for dependency failure"
  }

  Write-Host "[verify_phase4] install tool and pack"
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/install" `
    -BodyJson '{"itemCode":"tool:sql_tool","orgCode":"QA"}' | Out-Null
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/install" `
    -BodyJson '{"itemCode":"pack:data-quality-fix","orgCode":"QA","version":"v1.0.0"}' | Out-Null
  $installsAfterPack = Invoke-RestMethod -Uri "$baseUrl/api/v1/market/installs?orgCode=QA&limit=50" -Method Get
  if (-not ($installsAfterPack | Where-Object { $_.item_code -eq "pack:data-quality-fix" -and $_.installed_version -eq "v1.0.0" })) {
    throw "Pack install missing"
  }

  Write-Host "[verify_phase4] pack install gate for opc create"
  $jobCreate = Invoke-JsonRequest -Method "Post" -Path "/api/v1/opc/jobs" `
    -BodyJson '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"QA","inputPayload":"{\"intent\":\"phase4-pack-gate\"}"}'
  if (-not $jobCreate.jobCode) {
    throw "Pack gate create job should succeed"
  }

  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/uninstall" `
    -BodyJson '{"itemCode":"pack:data-quality-fix","orgCode":"QA"}' | Out-Null
  try {
    Invoke-JsonRequest -Method "Post" -Path "/api/v1/opc/jobs" `
      -BodyJson '{"packCode":"data-quality-fix","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"QA","inputPayload":"{\"intent\":\"phase4-pack-gate\"}"}' | Out-Null
    throw "Job create should fail when pack not installed"
  } catch {
    if ($_.Exception.Message -notmatch "FORBIDDEN|403") {
      throw
    }
  }

  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/install" `
    -BodyJson '{"itemCode":"pack:data-quality-fix","orgCode":"QA","version":"v1.0.0"}' | Out-Null

  Write-Host "[verify_phase4] pack upgrade and rollback"
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/items/pack:data-quality-fix/releases" -Role "ADMIN" `
    -BodyJson '{"version":"v1.0.1","manifest":{"kind":"CAPABILITY_PACK","packCode":"data-quality-fix","dependencies":{"tools":["sql_tool"]}},"artifacts":{"type":"builtin"},"status":"PUBLISHED","hash":"sha256:pack101","signature":"sig-pack101"}' | Out-Null
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/install" `
    -BodyJson '{"itemCode":"pack:data-quality-fix","orgCode":"QA","version":"v1.0.1"}' | Out-Null
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/rollback" `
    -BodyJson '{"itemCode":"pack:data-quality-fix","orgCode":"QA"}' | Out-Null
  $installsAfterRollback = Invoke-RestMethod -Uri "$baseUrl/api/v1/market/installs?orgCode=QA&limit=50" -Method Get
  if (-not ($installsAfterRollback | Where-Object { $_.item_code -eq "pack:data-quality-fix" -and $_.installed_version -eq "v1.0.0" })) {
    throw "Pack rollback failed"
  }

  Write-Host "[verify_phase4] tool disabled gate"
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/items/pack:sql-governance/releases" -Role "ADMIN" `
    -BodyJson '{"version":"v1.0.0","manifest":{"kind":"CAPABILITY_PACK","packCode":"sql-governance","dependencies":{"tools":["sql_tool"]}},"artifacts":{"type":"builtin"},"status":"PUBLISHED","hash":"sha256:sqlpack100","signature":"sig-sqlpack100"}' | Out-Null
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/install" `
    -BodyJson '{"itemCode":"pack:sql-governance","orgCode":"QA","version":"v1.0.0"}' | Out-Null
  $sqlGateJob = Invoke-JsonRequest -Method "Post" -Path "/api/v1/opc/jobs" `
    -BodyJson '{"packCode":"sql-governance","packVersion":"v1.0.0","riskLevel":"LOW","orgCode":"QA","inputPayload":"{\"intent\":\"phase4-gate\"}"}'
  if (-not $sqlGateJob.jobCode) {
    throw "Failed to create sql gate job"
  }
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/uninstall" `
    -BodyJson '{"itemCode":"tool:sql_tool","orgCode":"QA"}' | Out-Null
  try {
    Invoke-JsonRequest -Method "Post" -Path "/api/v1/opc/jobs/$($sqlGateJob.jobCode)/run" `
      -BodyJson '{"dataset":"customer_profile","rule":"sql_readonly","action":"query","toolCode":"sql_tool","sql":"SELECT 1","limit":1}' | Out-Null
    throw "Run should fail when sql tool disabled"
  } catch {
    if ($_.Exception.Message -notmatch "FORBIDDEN|403") {
      throw
    }
  }

  Write-Host "[verify_phase4] re-install tool and run"
  Invoke-JsonRequest -Method "Post" -Path "/api/v1/market/install" `
    -BodyJson '{"itemCode":"tool:sql_tool","orgCode":"QA"}' | Out-Null
  $runResult = Invoke-JsonRequest -Method "Post" -Path "/api/v1/opc/jobs/$($sqlGateJob.jobCode)/run" `
    -BodyJson '{"dataset":"customer_profile","rule":"sql_readonly","action":"query","toolCode":"sql_tool","sql":"SELECT 1","limit":1}'
  if ($runResult.status -notin @("DONE", "FAILED")) {
    throw "Unexpected run status after tool reinstall: $($runResult.status)"
  }
  if ("SUCCESS" -ne [string]$runResult.result.status) {
    throw "Expected runtime result SUCCESS after tool reinstall"
  }

  Write-Host "[verify_phase4] success"
}
finally {
  Ensure-Config -Value "false"
}
