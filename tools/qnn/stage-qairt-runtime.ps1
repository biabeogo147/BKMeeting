[CmdletBinding()]
param(
    [string]$QnnHome,
    [string]$SourceLibDir,
    [string]$DestinationDir
)

$ErrorActionPreference = "Stop"
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path

function Assert-PathExists {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Path,
        [Parameter(Mandatory = $true)]
        [string]$Label
    )

    if (-not (Test-Path -LiteralPath $Path)) {
        throw "$Label not found: $Path"
    }
}

function Get-FirstExistingPath {
    param(
        [Parameter(Mandatory = $true)]
        [string[]]$Candidates
    )

    foreach ($candidate in $Candidates) {
        if ([string]::IsNullOrWhiteSpace($candidate)) {
            continue
        }
        if (Test-Path -LiteralPath $candidate) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }

    return $null
}

$AndroidSdkPath = Get-FirstExistingPath -Candidates @($env:ANDROID_SDK_ROOT, $env:ANDROID_HOME)

$QnnHome = if ($QnnHome) {
    $QnnHome
} else {
    Get-FirstExistingPath -Candidates @(
        $env:QNN_SDK_ROOT,
        $env:QAIRT_ROOT,
        $(if ($AndroidSdkPath) { Join-Path $AndroidSdkPath "qairt\2.46.0.260424" })
    )
}

$SourceLibDir = if ($SourceLibDir) {
    $SourceLibDir
} else {
    Join-Path $QnnHome "lib\aarch64-android"
}

$DestinationDir = if ($DestinationDir) {
    $DestinationDir
} else {
    Join-Path $RepoRoot "app\src\main\jniLibs\arm64-v8a"
}

Assert-PathExists -Path $QnnHome -Label "QNN SDK root"
Assert-PathExists -Path $SourceLibDir -Label "QNN Android library directory"

$patterns = @(
    "libQnnSystem.so",
    "libQnnHtp.so",
    "libQnnHtpPrepare.so",
    "libQnnHtpV*.so"
)

$selectedFiles = foreach ($pattern in $patterns) {
    Get-ChildItem -LiteralPath $SourceLibDir -Filter $pattern -File
}

$selectedFiles = $selectedFiles | Sort-Object FullName -Unique

if (-not $selectedFiles) {
    throw "No QNN HTP runtime libraries matched in $SourceLibDir"
}

New-Item -ItemType Directory -Force $DestinationDir | Out-Null

Write-Host "Staging QNN runtime libraries from $SourceLibDir to $DestinationDir"
foreach ($file in $selectedFiles) {
    Copy-Item -LiteralPath $file.FullName -Destination (Join-Path $DestinationDir $file.Name) -Force
}

Write-Host ""
Write-Host "Staged runtime library inventory:"
foreach ($file in $selectedFiles) {
    $destinationPath = Join-Path $DestinationDir $file.Name
    $hash = (Get-FileHash -LiteralPath $destinationPath -Algorithm SHA256).Hash
    Write-Host ("  {0}  SHA256={1}" -f $file.Name, $hash)
}

$rpcBridge = Get-ChildItem -LiteralPath $SourceLibDir -Filter "libcdsprpc*.so" -File -ErrorAction SilentlyContinue
if (-not $rpcBridge) {
    Write-Host ""
    Write-Host "Note: no libcdsprpc*.so found in $SourceLibDir"
    Write-Host "If strict HTP validation later fails on RPC bridge loading, source that library from the device-compatible runtime package."
}
