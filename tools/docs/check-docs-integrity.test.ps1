Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

function New-TempRepoFixture {
    param(
        [string]$Name
    )

    $root = Join-Path ([System.IO.Path]::GetTempPath()) ("bkmeeting-docs-test-" + $Name + "-" + [guid]::NewGuid().ToString("N"))
    New-Item -ItemType Directory -Force -Path $root | Out-Null

    foreach ($path in @(
        "docs",
        "docs/evidence",
        "docs/plans",
        "docs/plans/active",
        "docs/plans/completed"
    )) {
        New-Item -ItemType Directory -Force -Path (Join-Path $root $path) | Out-Null
    }

    Set-Content -Path (Join-Path $root "README.md") -Value "# Fixture`n" -Encoding UTF8
    Set-Content -Path (Join-Path $root "docs/README.md") -Value "# Docs`n" -Encoding UTF8
    Set-Content -Path (Join-Path $root "docs/architecture.md") -Value "# Architecture`n`n## Runtime truth`n" -Encoding UTF8
    Set-Content -Path (Join-Path $root "docs/qualcomm-npu-operations.md") -Value "# Qualcomm NPU Operations`n" -Encoding UTF8
    Set-Content -Path (Join-Path $root "docs/evidence/README.md") -Value "# Evidence`n" -Encoding UTF8
    Set-Content -Path (Join-Path $root "docs/plans/README.md") -Value "# Plans`n" -Encoding UTF8
    Set-Content -Path (Join-Path $root "docs/plans/TEMPLATE.md") -Value "# Template`n" -Encoding UTF8
    Set-Content -Path (Join-Path $root "docs/plans/active/example.md") -Value "# Active`n" -Encoding UTF8
    Set-Content -Path (Join-Path $root "docs/plans/completed/README.md") -Value "# Completed`n" -Encoding UTF8

    return $root
}

function Invoke-IntegrityScript {
    param(
        [string]$RepoRoot
    )

    $scriptPath = Join-Path $PSScriptRoot "check-docs-integrity.ps1"
    $output = & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $scriptPath -RepoRoot $RepoRoot 2>&1
    return [pscustomobject]@{
        ExitCode = $LASTEXITCODE
        Output = ($output -join "`n")
    }
}

function Assert-True {
    param(
        [bool]$Condition,
        [string]$Message
    )

    if (-not $Condition) {
        throw $Message
    }
}

$validRoot = New-TempRepoFixture -Name "valid"
Set-Content -Path (Join-Path $validRoot "docs/qualcomm-npu-operations.md") -Value @"
# Operations

- internal: [runtime truth](architecture.md#runtime-truth)
- sibling: quantized-viet-asr-model
"@ -Encoding UTF8
$validResult = Invoke-IntegrityScript -RepoRoot $validRoot
Assert-True ($validResult.ExitCode -eq 0) "Expected valid fixture to pass, got exit code $($validResult.ExitCode). Output: $($validResult.Output)"
Assert-True ($validResult.Output -match "WARNING") "Expected valid fixture to emit an external-reference warning."

$absoluteRoot = New-TempRepoFixture -Name "absolute"
Set-Content -Path (Join-Path $absoluteRoot "docs/README.md") -Value @"
# Docs

- bad path: D:\workstation\secret
"@ -Encoding UTF8
$absoluteResult = Invoke-IntegrityScript -RepoRoot $absoluteRoot
Assert-True ($absoluteResult.ExitCode -ne 0) "Expected absolute-path fixture to fail."
Assert-True ($absoluteResult.Output -match "machine-specific") "Expected absolute-path failure output to mention machine-specific paths."

$missingRoot = New-TempRepoFixture -Name "missing"
Set-Content -Path (Join-Path $missingRoot "docs/README.md") -Value @"
# Docs

- missing: [nope](./missing.md)
"@ -Encoding UTF8
$missingResult = Invoke-IntegrityScript -RepoRoot $missingRoot
Assert-True ($missingResult.ExitCode -ne 0) "Expected missing-link fixture to fail."
Assert-True ($missingResult.Output -match "Missing local markdown target") "Expected missing-link failure output to mention the missing target."

$anchorRoot = New-TempRepoFixture -Name "anchor"
Set-Content -Path (Join-Path $anchorRoot "docs/README.md") -Value @"
# Docs

- bad anchor: [missing section](architecture.md#missing-section)
"@ -Encoding UTF8
$anchorResult = Invoke-IntegrityScript -RepoRoot $anchorRoot
Assert-True ($anchorResult.ExitCode -ne 0) "Expected missing-anchor fixture to fail."
Assert-True ($anchorResult.Output -match "Missing markdown heading anchor") "Expected missing-anchor output to identify the invalid anchor."

Write-Host "PASS check-docs-integrity.test.ps1"
