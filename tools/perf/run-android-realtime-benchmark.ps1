[CmdletBinding()]
param(
    [string]$Serial = "emulator-5554",
    [int]$RunCount = 3,
    [string]$OutputRoot = "artifacts/perf",
    [string]$SessionLabel = "realtime-cpu-baseline",
    [switch]$SkipBuild,
    [switch]$SkipInstall,
    [int]$LaunchTimeoutSeconds = 45,
    [int]$CompletionTimeoutSeconds = 180
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
if (Get-Variable -Name PSNativeCommandUseErrorActionPreference -ErrorAction SilentlyContinue) {
    $PSNativeCommandUseErrorActionPreference = $false
}

$repoRoot = (Resolve-Path -Path (Join-Path $PSScriptRoot "..\..")).Path
$adbFallback = "D:\dev\android_sdk\platform-tools\adb.exe"
$gradleWrapper = Join-Path -Path $repoRoot -ChildPath "gradlew.bat"
$appApkPath = Join-Path -Path $repoRoot -ChildPath "app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk"
$packageName = "com.navis.bkacs"
$activityName = "com.navis.bkacs/.MainActivity"
$safeSessionLabel = ($SessionLabel -replace "[^A-Za-z0-9_-]", "-").Trim("-")
if ([string]::IsNullOrWhiteSpace($safeSessionLabel)) {
    $safeSessionLabel = "realtime-cpu-baseline"
}
$sessionDirName = "{0}-{1}-{2}" -f (Get-Date -Format "yyyyMMdd"), $safeSessionLabel, (Get-Date -Format "HHmmss")
$sessionDir = Join-Path -Path $repoRoot -ChildPath (Join-Path $OutputRoot $sessionDirName)
$summaryScript = Join-Path -Path $PSScriptRoot -ChildPath "summarize-android-realtime-benchmark.ps1"

function Resolve-AdbPath {
    $candidateRoots = @($env:ANDROID_SDK_ROOT, $env:ANDROID_HOME)
    foreach ($root in $candidateRoots) {
        if ([string]::IsNullOrWhiteSpace($root)) {
            continue
        }
        $candidate = Join-Path -Path $root -ChildPath "platform-tools\adb.exe"
        if (Test-Path -Path $candidate) {
            return $candidate
        }
    }

    $command = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($command) {
        return $command.Source
    }

    if (Test-Path -Path $adbFallback) {
        return $adbFallback
    }

    throw "Unable to resolve adb.exe. Set ANDROID_SDK_ROOT/ANDROID_HOME or install platform-tools."
}

function Invoke-Adb {
    param(
        [Parameter(Mandatory = $true)]
        [string[]]$Arguments
    )

    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $script:AdbPath
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $allArguments = @("-s", $Serial) + $Arguments
    $psi.Arguments = ($allArguments | ForEach-Object {
        if ($_ -match '\s') { '"' + $_ + '"' } else { $_ }
    }) -join ' '

    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $psi
    [void]$process.Start()
    $stdout = $process.StandardOutput.ReadToEnd()
    $stderr = $process.StandardError.ReadToEnd()
    $process.WaitForExit()

    if ($process.ExitCode -ne 0) {
        throw "adb failed: $($Arguments -join ' ')`n$stdout`n$stderr"
    }
    if (-not [string]::IsNullOrWhiteSpace($stderr)) {
        Write-Verbose $stderr.Trim()
    }
    return ($stdout + $stderr).Trim()
}

function Export-UiArtifacts {
    param(
        [string]$RunDir,
        [string]$Prefix
    )

    $remoteXml = "/sdcard/${Prefix}.xml"
    $remotePng = "/sdcard/${Prefix}.png"
    $localXml = Join-Path -Path $RunDir -ChildPath "${Prefix}.xml"
    $localPng = Join-Path -Path $RunDir -ChildPath "${Prefix}.png"

    Invoke-Adb -Arguments @("shell", "uiautomator", "dump", $remoteXml) | Out-Null
    Invoke-Adb -Arguments @("pull", $remoteXml, $localXml) | Out-Null
    Invoke-Adb -Arguments @("shell", "screencap", "-p", $remotePng) | Out-Null
    Invoke-Adb -Arguments @("pull", $remotePng, $localPng) | Out-Null

    return $localXml
}

function Find-UiNodeByResourceId {
    param(
        [System.Xml.XmlNode]$Node,
        [string]$ResourceId
    )

    if ($null -eq $Node) {
        return $null
    }

    if ($Node.Attributes) {
        $resourceAttr = $Node.Attributes["resource-id"]
        if ($resourceAttr -and $resourceAttr.Value -eq $ResourceId) {
            return $Node
        }
    }

    foreach ($child in $Node.ChildNodes) {
        $found = Find-UiNodeByResourceId -Node $child -ResourceId $ResourceId
        if ($null -ne $found) {
            return $found
        }
    }

    return $null
}

function Get-UiNodeText {
    param(
        [string]$XmlPath,
        [string]$ResourceId
    )

    [xml]$doc = Get-Content -Path $XmlPath -Raw
    $node = Find-UiNodeByResourceId -Node $doc.DocumentElement -ResourceId $ResourceId
    if ($null -eq $node) {
        return ""
    }
    $textAttr = $node.Attributes["text"]
    if ($textAttr) {
        return $textAttr.Value
    }
    return ""
}

function Get-UiNodeTapPoint {
    param(
        [string]$XmlPath,
        [string]$ResourceId
    )

    [xml]$doc = Get-Content -Path $XmlPath -Raw
    $node = Find-UiNodeByResourceId -Node $doc.DocumentElement -ResourceId $ResourceId
    if ($null -eq $node) {
        throw "Unable to find resource-id $ResourceId in $XmlPath"
    }

    $boundsAttr = $node.Attributes["bounds"]
    if ($null -eq $boundsAttr -or $boundsAttr.Value -notmatch "\[(\d+),(\d+)\]\[(\d+),(\d+)\]") {
        throw "Unable to parse bounds for $ResourceId in $XmlPath"
    }

    $left = [int]$Matches[1]
    $top = [int]$Matches[2]
    $right = [int]$Matches[3]
    $bottom = [int]$Matches[4]

    return [pscustomobject]@{
        x = [int](($left + $right) / 2)
        y = [int](($top + $bottom) / 2)
    }
}

function Wait-ForUiCondition {
    param(
        [string]$RunDir,
        [string]$Prefix,
        [int]$TimeoutSeconds,
        [scriptblock]$Condition
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        $xmlPath = Export-UiArtifacts -RunDir $RunDir -Prefix $Prefix
        if (& $Condition $xmlPath) {
            return $xmlPath
        }
        Start-Sleep -Milliseconds 750
    }

    throw "Timed out waiting for UI condition: $Prefix"
}

function Get-LatestPerfJsonFromLogcat {
    $log = Invoke-Adb -Arguments @("logcat", "-d", "-s", "ASR_PERF:I", "*:S")
    $lines = @($log -split "`r?`n")
    [array]::Reverse($lines)
    foreach ($line in $lines) {
        if ($line -match "ASR_PERF:\s+(\{.*\})$") {
            return $Matches[1]
        }
    }
    throw "Unable to find ASR_PERF JSON in logcat output."
}

$script:AdbPath = Resolve-AdbPath
New-Item -ItemType Directory -Path $sessionDir -Force | Out-Null

if (-not $SkipBuild) {
    & $gradleWrapper :app:assembleCpuCompatDebug --no-daemon
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle build failed for :app:assembleCpuCompatDebug"
    }
}

if (-not (Test-Path -Path $appApkPath)) {
    throw "App APK not found at $appApkPath"
}

if (-not $SkipInstall) {
    Invoke-Adb -Arguments @("install", "-r", $appApkPath) | Out-Null
}

for ($index = 1; $index -le $RunCount; $index++) {
    $runDir = Join-Path -Path $sessionDir -ChildPath ("run-{0:d2}" -f $index)
    New-Item -ItemType Directory -Path $runDir -Force | Out-Null

    Invoke-Adb -Arguments @("logcat", "-c") | Out-Null
    Invoke-Adb -Arguments @("shell", "am", "force-stop", $packageName) | Out-Null
    Invoke-Adb -Arguments @("shell", "am", "start", "-W", "-n", $activityName) | Out-Null

    $initialXml = Wait-ForUiCondition -RunDir $runDir -Prefix "ui-initial" -TimeoutSeconds $LaunchTimeoutSeconds -Condition {
        param($xmlPath)
        (Get-UiNodeText -XmlPath $xmlPath -ResourceId "com.navis.bkacs:id/tv_state") -eq "INITIALIZED"
    }

    $tapPoint = Get-UiNodeTapPoint -XmlPath $initialXml -ResourceId "com.navis.bkacs:id/btn_test_sample"
    Invoke-Adb -Arguments @("shell", "input", "tap", "$($tapPoint.x)", "$($tapPoint.y)") | Out-Null

    try {
        Wait-ForUiCondition -RunDir $runDir -Prefix "ui-mid" -TimeoutSeconds 30 -Condition {
            param($xmlPath)
            -not [string]::IsNullOrWhiteSpace((Get-UiNodeText -XmlPath $xmlPath -ResourceId "com.navis.bkacs:id/tv_realtime"))
        } | Out-Null
    } catch {
        Write-Warning "Run $index did not surface mid partial before timeout; continuing to final capture."
    }

    Wait-ForUiCondition -RunDir $runDir -Prefix "ui-final" -TimeoutSeconds $CompletionTimeoutSeconds -Condition {
        param($xmlPath)
        $state = Get-UiNodeText -XmlPath $xmlPath -ResourceId "com.navis.bkacs:id/tv_state"
        $finalText = Get-UiNodeText -XmlPath $xmlPath -ResourceId "com.navis.bkacs:id/tv_final"
        ($state -eq "STOPPED") -and (-not [string]::IsNullOrWhiteSpace($finalText))
    } | Out-Null

    $logcatPath = Join-Path -Path $runDir -ChildPath "logcat.txt"
    Invoke-Adb -Arguments @("logcat", "-d") | Set-Content -Path $logcatPath -Encoding UTF8

    $perfJson = Get-LatestPerfJsonFromLogcat
    $benchmarkPath = Join-Path -Path $runDir -ChildPath "benchmark.json"
    $perfJson | Set-Content -Path $benchmarkPath -Encoding UTF8
}

& $summaryScript -RunRoot $sessionDir
if ($LASTEXITCODE -ne 0) {
    throw "Benchmark summary script failed."
}

Write-Host "Benchmark session completed: $sessionDir"
