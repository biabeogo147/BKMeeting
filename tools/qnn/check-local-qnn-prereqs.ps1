[CmdletBinding()]
param(
    [switch]$RequireBuiltArtifacts,
    [switch]$PrintPathsOnly
)

$ErrorActionPreference = "Stop"
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path

function Get-LocalPropertiesValue {
    param(
        [Parameter(Mandatory = $true)]
        [string]$PropertiesPath,
        [Parameter(Mandatory = $true)]
        [string]$Key
    )

    if (-not (Test-Path -LiteralPath $PropertiesPath)) {
        return $null
    }

    foreach ($line in Get-Content -LiteralPath $PropertiesPath) {
        if (-not $line.StartsWith("$Key=")) {
            continue
        }

        $value = $line.Substring($Key.Length + 1).Trim()
        return $value.Replace("\:", ":").Replace("\\", "\")
    }

    return $null
}

function Get-FirstExistingPath {
    param(
        [Parameter(Mandatory = $true)]
        [AllowEmptyCollection()]
        [AllowEmptyString()]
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

function Get-ResolvedCommand {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name,
        [AllowEmptyCollection()]
        [AllowEmptyString()]
        [string[]]$CandidatePaths = @()
    )

    foreach ($candidate in $CandidatePaths) {
        if ([string]::IsNullOrWhiteSpace($candidate)) {
            continue
        }
        if (Test-Path -LiteralPath $candidate) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }

    $command = Get-Command -Name $Name -ErrorAction SilentlyContinue
    if ($command -and $command.Source) {
        return $command.Source
    }

    return $null
}

function Add-CheckResult {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name,
        [Parameter(Mandatory = $true)]
        [bool]$Passed,
        [string]$Value,
        [string]$Failure
    )

    $script:CheckResults.Add([pscustomobject]@{
        Name = $Name
        Passed = $Passed
        Value = $Value
        Failure = $Failure
    }) | Out-Null
}

function Add-PathCheck {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name,
        [string]$Path,
        [Parameter(Mandatory = $true)]
        [string]$Failure
    )

    Add-CheckResult -Name $Name -Passed (-not [string]::IsNullOrWhiteSpace($Path)) -Value $Path -Failure $Failure
}

$CheckResults = New-Object System.Collections.Generic.List[object]
$LocalPropertiesPath = Join-Path $RepoRoot "local.properties"
$SdkFromLocalProperties = Get-LocalPropertiesValue -PropertiesPath $LocalPropertiesPath -Key "sdk.dir"
$AndroidSdkRoot = Get-FirstExistingPath -Candidates @(
    $env:ANDROID_SDK_ROOT,
    $env:ANDROID_HOME,
    $SdkFromLocalProperties
)
$AndroidNdkRoot = Get-FirstExistingPath -Candidates @(
    $env:ANDROID_NDK_ROOT,
    $(if ($AndroidSdkRoot) { Join-Path $AndroidSdkRoot "android-ndk-r26c" }),
    $(if ($AndroidSdkRoot) { Join-Path $AndroidSdkRoot "ndk\android-ndk-r26c" }),
    $(if ($AndroidSdkRoot) { Join-Path $AndroidSdkRoot "ndk\30.0.14904198" })
)
$QairtRoot = Get-FirstExistingPath -Candidates @(
    $env:QNN_SDK_ROOT,
    $env:QAIRT_ROOT,
    $(if ($AndroidSdkRoot) { Join-Path $AndroidSdkRoot "qairt\2.45.0" }),
    $(if ($AndroidSdkRoot) { Join-Path $AndroidSdkRoot "qairt\2.46.0.260424" })
)
$JavaHome = Get-FirstExistingPath -Candidates @(
    $env:JAVA_HOME,
    "D:\dev\jdk-21"
)

$SshCommand = Get-ResolvedCommand -Name "ssh" -CandidatePaths @()
$AdbCommand = Get-ResolvedCommand -Name "adb" -CandidatePaths @(
    $(if ($AndroidSdkRoot) { Join-Path $AndroidSdkRoot "platform-tools\adb.exe" })
)
$JavaCommand = Get-ResolvedCommand -Name "java" -CandidatePaths @(
    $(if ($JavaHome) { Join-Path $JavaHome "bin\java.exe" })
)

$OfficialSupportLibDir = Join-Path $RepoRoot "app\src\qnnOfficialArm64\minimal-jniLibs\arm64-v8a"
$OfficialSupportLibFiles = if (Test-Path -LiteralPath $OfficialSupportLibDir) {
    Get-ChildItem -LiteralPath $OfficialSupportLibDir -Filter "*.so" -File | Sort-Object Name
} else {
    @()
}
$QnnRuntimeSdkLibDir = if ($QairtRoot) {
    Join-Path $QairtRoot "lib\aarch64-android"
} else {
    $null
}
$QnnRuntimeApk = Join-Path $RepoRoot "app\build\outputs\apk\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug.apk"
$QnnRuntimeTestApk = Join-Path $RepoRoot "app\build\outputs\apk\androidTest\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug-androidTest.apk"

Add-PathCheck -Name "ssh" -Path $SshCommand -Failure "ssh not found on PATH"
Add-PathCheck -Name "adb" -Path $AdbCommand -Failure "adb not found on PATH or under Android SDK platform-tools"
Add-PathCheck -Name "java" -Path $JavaCommand -Failure "java not found on PATH or under JAVA_HOME"
Add-PathCheck -Name "ANDROID_SDK_ROOT" -Path $AndroidSdkRoot -Failure "Android SDK root not found from ANDROID_SDK_ROOT, ANDROID_HOME, or local.properties sdk.dir"
Add-PathCheck -Name "ANDROID_NDK_ROOT" -Path $AndroidNdkRoot -Failure "Android NDK root not found from ANDROID_NDK_ROOT or expected SDK r26c locations"
Add-PathCheck -Name "QAIRT_ROOT" -Path $QairtRoot -Failure "QAIRT/QNN root not found from QNN_SDK_ROOT, QAIRT_ROOT, or Android SDK qairt\\2.45.0 / qairt\\2.46.0.260424"
Add-CheckResult -Name "OFFICIAL_SUPPORT_LIB_DIR" -Passed (Test-Path -LiteralPath $OfficialSupportLibDir) -Value $OfficialSupportLibDir -Failure "Missing app/src/qnnOfficialArm64/minimal-jniLibs/arm64-v8a"
Add-CheckResult -Name "OFFICIAL_SUPPORT_LIB_COUNT" -Passed ($OfficialSupportLibFiles.Count -gt 0) -Value ($OfficialSupportLibFiles.Name -join ", ") -Failure "No official QNN support .so files found under app/src/qnnOfficialArm64/minimal-jniLibs/arm64-v8a"
Add-CheckResult -Name "QAIRT_ANDROID_LIB_DIR" -Passed (Test-Path -LiteralPath $QnnRuntimeSdkLibDir) -Value $QnnRuntimeSdkLibDir -Failure "Missing QAIRT Android runtime libs under <QAIRT_ROOT>\\lib\\aarch64-android"

if ($RequireBuiltArtifacts) {
    Add-CheckResult -Name "QNN_OFFICIAL_ARM64_APK" -Passed (Test-Path -LiteralPath $QnnRuntimeApk) -Value $QnnRuntimeApk -Failure "Missing qnnOfficialArm64 app APK. Build :app:assembleQnnOfficialArm64Debug first."
    Add-CheckResult -Name "QNN_OFFICIAL_ARM64_ANDROID_TEST_APK" -Passed (Test-Path -LiteralPath $QnnRuntimeTestApk) -Value $QnnRuntimeTestApk -Failure "Missing qnnOfficialArm64 androidTest APK. Build :app:assembleQnnOfficialArm64DebugAndroidTest first."
}

$Failures = @($CheckResults | Where-Object { -not $_.Passed })

if ($PrintPathsOnly) {
    foreach ($result in $CheckResults) {
        $value = if ([string]::IsNullOrWhiteSpace($result.Value)) { "<missing>" } else { $result.Value }
        Write-Output ("{0}={1}" -f $result.Name, $value)
    }
} else {
    Write-Host "BKMeeting local QNN prerequisite check"
    Write-Host ("Repo root: {0}" -f $RepoRoot)
    Write-Host ""
    foreach ($result in $CheckResults) {
        if ($result.Passed) {
            Write-Host ("[OK]   {0}: {1}" -f $result.Name, $result.Value)
        } else {
            Write-Host ("[FAIL] {0}: {1}" -f $result.Name, $result.Failure)
        }
    }
    Write-Host ""
    Write-Host "Summary"
    Write-Host ("  Passed: {0}" -f (($CheckResults | Where-Object Passed).Count))
    Write-Host ("  Failed: {0}" -f $Failures.Count)
}

if ($Failures.Count -gt 0) {
    foreach ($failure in $Failures) {
        Write-Error $failure.Failure
    }
    exit 1
}

exit 0
