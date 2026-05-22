[CmdletBinding(SupportsShouldProcess = $true)]
param(
    [Parameter(Mandatory = $true)]
    [int]$AdbPort,
    [switch]$SkipInstall,
    [switch]$RunProbeOnly,
    [switch]$RunDirectProbe,
    [switch]$RunRetainedStrict,
    [switch]$RunPrecompiledStrict,
    [switch]$RunAutoFallback,
    [string]$LogRoot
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

function Get-AdbCommand {
    $adb = Get-Command adb -ErrorAction SilentlyContinue
    if ($adb -and $adb.Source) {
        return $adb.Source
    }

    $localProperties = Join-Path $RepoRoot "local.properties"
    if (Test-Path -LiteralPath $localProperties) {
        foreach ($line in Get-Content -LiteralPath $localProperties) {
            if ($line -notmatch "^sdk\.dir=(.+)$") {
                continue
            }
            $sdkDir = $Matches[1].Trim().Replace("\:", ":").Replace("\\", "\")
            $candidate = Join-Path $sdkDir "platform-tools\adb.exe"
            if (Test-Path -LiteralPath $candidate) {
                return (Resolve-Path -LiteralPath $candidate).Path
            }
        }
    }

    throw "adb not found on PATH and could not infer it from local.properties"
}

function Resolve-FirstExistingPath {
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

function Invoke-LoggedCommand {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Label,
        [Parameter(Mandatory = $true)]
        [string]$Command,
        [Parameter(Mandatory = $true)]
        [string[]]$Arguments,
        [Parameter(Mandatory = $true)]
        [string]$OutputPath
    )

    Write-Host ""
    Write-Host ("==> {0}" -f $Label)
    Write-Host ("    {0} {1}" -f $Command, ($Arguments -join " "))

    $previousErrorActionPreference = $ErrorActionPreference
    $hasNativePreferenceVariable = $null -ne (Get-Variable -Name PSNativeCommandUseErrorActionPreference -ErrorAction SilentlyContinue)
    $previousNativePreference = $null
    try {
        $ErrorActionPreference = "Continue"
        if ($hasNativePreferenceVariable) {
            $previousNativePreference = $PSNativeCommandUseErrorActionPreference
            $PSNativeCommandUseErrorActionPreference = $false
        }

        $combinedOutput = @(& $Command @Arguments 2>&1)
        $exitCode = $LASTEXITCODE

        if ($combinedOutput.Count -gt 0) {
            $combinedOutput | ForEach-Object { $_.ToString() } | Tee-Object -FilePath $OutputPath
        } else {
            Set-Content -LiteralPath $OutputPath -Value $null
        }

        if ($exitCode -ne 0) {
            throw ("{0} failed with exit code {1}. See {2}" -f $Label, $exitCode, $OutputPath)
        }
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
        if ($hasNativePreferenceVariable) {
            $PSNativeCommandUseErrorActionPreference = $previousNativePreference
        }
    }
}

function New-LogFilePath {
    param(
        [Parameter(Mandatory = $true)]
        [string]$BaseDirectory,
        [Parameter(Mandatory = $true)]
        [string]$Stem
    )

    return (Join-Path $BaseDirectory ("{0}.log" -f $Stem))
}

function Get-InstrumentationCommand {
    param(
        [Parameter(Mandatory = $true)]
        [string]$TestClass,
        [switch]$RequireQnnHtp,
        [switch]$AllowAutoQnn
    )

    $args = @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "shell", "am", "instrument", "-w", "-r")
    if ($RequireQnnHtp) {
        $args += @("-e", "qnn.htp.required", "true")
    }
    if ($AllowAutoQnn) {
        $args += @("-e", "qnn.auto.allowQnn", "true")
    }
    $args += @("-e", "class", $TestClass, "com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner")
    return ,$args
}

$AdbCommand = Get-AdbCommand
$LocalProperties = Join-Path $RepoRoot "local.properties"
$SdkFromLocalProperties = Get-LocalPropertiesValue -PropertiesPath $LocalProperties -Key "sdk.dir"
$AndroidSdkRoot = Resolve-FirstExistingPath -Candidates @(
    $env:ANDROID_SDK_ROOT,
    $env:ANDROID_HOME,
    $SdkFromLocalProperties
)
$QairtRoot = Resolve-FirstExistingPath -Candidates @(
    $env:QNN_SDK_ROOT,
    $env:QAIRT_ROOT,
    $(if ($AndroidSdkRoot) { Join-Path $AndroidSdkRoot "qairt\2.45.0" }),
    $(if ($AndroidSdkRoot) { Join-Path $AndroidSdkRoot "qairt\2.46.0.260424" })
)
$AppApk = Join-Path $RepoRoot "app\build\outputs\apk\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug.apk"
$AppTestApk = Join-Path $RepoRoot "app\build\outputs\apk\androidTest\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug-androidTest.apk"
$ProbeBinary = Resolve-FirstExistingPath -Candidates @(
    (Join-Path $RepoRoot "tools\qnn\build\qnn_htp_probe"),
    (Join-Path $RepoRoot "tools\qnn\build\arm64-v8a\qnn_htp_probe")
)
$QnnLibDir = if ($QairtRoot) {
    Resolve-FirstExistingPath -Candidates @(
        (Join-Path $QairtRoot "lib\aarch64-android")
    )
} else {
    $null
}
$RemoteProbeRoot = "/data/local/tmp/qnn_probe"
$RemoteProbeLibDir = "$RemoteProbeRoot/arm64-v8a"
$Timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$ResolvedLogRoot = if ([string]::IsNullOrWhiteSpace($LogRoot)) {
    Join-Path $RepoRoot "artifacts\qnn-device-validation\$Timestamp"
} else {
    if ([System.IO.Path]::IsPathRooted($LogRoot)) {
        $LogRoot
    } else {
        Join-Path $RepoRoot $LogRoot
    }
}

if (-not ($RunProbeOnly -or $RunDirectProbe -or $RunRetainedStrict -or $RunPrecompiledStrict -or $RunAutoFallback)) {
    $RunDirectProbe = $true
    $RunRetainedStrict = $true
    $RunPrecompiledStrict = $true
}

if ($RunProbeOnly) {
    $RunDirectProbe = $true
    $RunRetainedStrict = $false
    $RunPrecompiledStrict = $false
    $RunAutoFallback = $false
}

New-Item -ItemType Directory -Force -Path $ResolvedLogRoot | Out-Null

Write-Host "BKMeeting QNN device validation"
Write-Host ("  ADB port : {0}" -f $AdbPort)
Write-Host ("  Log root : {0}" -f $ResolvedLogRoot)
Write-Host ("  Skip install      : {0}" -f ([bool]$SkipInstall))
Write-Host ("  Run probe only    : {0}" -f ([bool]$RunProbeOnly))
Write-Host ("  Run direct probe  : {0}" -f ([bool]$RunDirectProbe))
Write-Host ("  Run retained      : {0}" -f ([bool]$RunRetainedStrict))
Write-Host ("  Run precompiled   : {0}" -f ([bool]$RunPrecompiledStrict))
Write-Host ("  Run auto fallback : {0}" -f ([bool]$RunAutoFallback))

if (-not $PSCmdlet.ShouldProcess("ADB remote host 127.0.0.1:$AdbPort", "Run BKMeeting QNN validation ladder")) {
    Write-Host ""
    Write-Host "Planned commands will target:"
    Write-Host ("  APK         : {0}" -f $AppApk)
    Write-Host ("  AndroidTest : {0}" -f $AppTestApk)
    Write-Host ("  QAIRT libs  : {0}" -f $QnnLibDir)
    if ($RunRetainedStrict) {
        Write-Host ("  retained ASR strict  : {0}" -f ((Get-InstrumentationCommand -TestClass "com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest" -RequireQnnHtp) -join " "))
        Write-Host ("  retained VPCD strict : {0}" -f ((Get-InstrumentationCommand -TestClass "com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest" -RequireQnnHtp) -join " "))
    }
    if ($RunPrecompiledStrict) {
        Write-Host ("  precompiled ASR strict  : {0}" -f ((Get-InstrumentationCommand -TestClass "com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest" -RequireQnnHtp) -join " "))
        Write-Host ("  precompiled VPCD strict : {0}" -f ((Get-InstrumentationCommand -TestClass "com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest" -RequireQnnHtp) -join " "))
    }
    if ($RunAutoFallback) {
        Write-Host ("  auto ASR fallback  : {0}" -f ((Get-InstrumentationCommand -TestClass "com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest" -AllowAutoQnn) -join " "))
        Write-Host ("  auto VPCD fallback : {0}" -f ((Get-InstrumentationCommand -TestClass "com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest" -AllowAutoQnn) -join " "))
    }
    return
}

Invoke-LoggedCommand -Label "adb devices" -Command $AdbCommand -Arguments @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "devices", "-l") -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "00-adb-devices")
$DeviceLines = Get-Content -LiteralPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "00-adb-devices") | Where-Object {
    $_ -match "\sdevice(\s|$)" -and $_ -notmatch "^List of devices attached"
}
if (-not $DeviceLines) {
    throw "No device reported by adb -H 127.0.0.1 -P $AdbPort devices -l"
}

Invoke-LoggedCommand -Label "adb getprop ro.product.model" -Command $AdbCommand -Arguments @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "shell", "getprop", "ro.product.model") -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "01-device-model")

if (-not $SkipInstall) {
    if (-not (Test-Path -LiteralPath $AppApk)) {
        throw "Missing qnnOfficialArm64 app APK: $AppApk"
    }
    if (-not (Test-Path -LiteralPath $AppTestApk)) {
        throw "Missing qnnOfficialArm64 androidTest APK: $AppTestApk"
    }

    Invoke-LoggedCommand -Label "adb install app APK" -Command $AdbCommand -Arguments @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "install", "-r", $AppApk) -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "02-install-app")
    Invoke-LoggedCommand -Label "adb install androidTest APK" -Command $AdbCommand -Arguments @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "install", "-r", $AppTestApk) -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "03-install-androidTest")
}

if ($RunDirectProbe) {
    if (-not $ProbeBinary) {
        throw "Missing qnn_htp_probe binary under tools/qnn/build. Build tools/qnn/qnn_htp_probe.cpp for Android first."
    }

    if (-not (Test-Path -LiteralPath $QnnLibDir)) {
        throw "Missing QAIRT Android runtime libs directory: $QnnLibDir"
    }

    Invoke-LoggedCommand -Label "adb prepare probe directory" -Command $AdbCommand -Arguments @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "shell", "mkdir", "-p", $RemoteProbeRoot) -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "04-probe-mkdir")
    Invoke-LoggedCommand -Label "adb push qnn_htp_probe" -Command $AdbCommand -Arguments @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "push", $ProbeBinary, "$RemoteProbeRoot/qnn_htp_probe") -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "05-probe-push-binary")
    Invoke-LoggedCommand -Label "adb push staged QNN libs" -Command $AdbCommand -Arguments @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "push", $QnnLibDir, "$RemoteProbeRoot/") -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "06-probe-push-libs")
    Invoke-LoggedCommand -Label "adb chmod qnn_htp_probe" -Command $AdbCommand -Arguments @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "shell", "chmod", "755", "$RemoteProbeRoot/qnn_htp_probe") -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "07-probe-chmod")
    Invoke-LoggedCommand -Label "direct QAIRT probe" -Command $AdbCommand -Arguments @("-H", "127.0.0.1", "-P", $AdbPort.ToString(), "shell", "sh", "-c", "cd $RemoteProbeRoot && LD_LIBRARY_PATH=${RemoteProbeLibDir}:${RemoteProbeRoot} /system/bin/linker64 $RemoteProbeRoot/qnn_htp_probe") -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "08-qairt-probe")
}

if ($RunRetainedStrict) {
    Invoke-LoggedCommand -Label "retained ASR strict HTP" -Command $AdbCommand -Arguments (Get-InstrumentationCommand -TestClass "com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest" -RequireQnnHtp) -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "09-retained-asr-strict")
    Invoke-LoggedCommand -Label "retained VPCD strict HTP" -Command $AdbCommand -Arguments (Get-InstrumentationCommand -TestClass "com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest" -RequireQnnHtp) -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "10-retained-vpcd-strict")
}

if ($RunPrecompiledStrict) {
    Invoke-LoggedCommand -Label "precompiled ASR strict HTP" -Command $AdbCommand -Arguments (Get-InstrumentationCommand -TestClass "com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest" -RequireQnnHtp) -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "11-precompiled-asr-strict")
    Invoke-LoggedCommand -Label "precompiled VPCD strict HTP" -Command $AdbCommand -Arguments (Get-InstrumentationCommand -TestClass "com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest" -RequireQnnHtp) -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "12-precompiled-vpcd-strict")
}

if ($RunAutoFallback) {
    Invoke-LoggedCommand -Label "AUTO ASR fallback" -Command $AdbCommand -Arguments (Get-InstrumentationCommand -TestClass "com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest" -AllowAutoQnn) -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "13-auto-asr-fallback")
    Invoke-LoggedCommand -Label "AUTO VPCD fallback" -Command $AdbCommand -Arguments (Get-InstrumentationCommand -TestClass "com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest" -AllowAutoQnn) -OutputPath (New-LogFilePath -BaseDirectory $ResolvedLogRoot -Stem "14-auto-vpcd-fallback")
}

Write-Host ""
Write-Host ("Validation logs saved under {0}" -f $ResolvedLogRoot)
