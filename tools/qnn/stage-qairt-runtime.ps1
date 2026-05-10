[CmdletBinding()]
param(
    [string]$QnnHome = "D:\dev\android_sdk\qairt\2.46.0.260424",
    [string]$SourceLibDir = "D:\dev\android_sdk\qairt\2.46.0.260424\lib\aarch64-android",
    [string]$DestinationDir = "D:\DS-AI\BKMeeting-Research\BKMeeting\app\src\main\jniLibs\arm64-v8a"
)

$ErrorActionPreference = "Stop"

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
