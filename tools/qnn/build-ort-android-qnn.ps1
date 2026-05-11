[CmdletBinding()]
param(
    [string]$OrtSourceRoot,
    [string]$QnnHome,
    [string]$AndroidSdkPath,
    [string]$AndroidNdkPath,
    [string]$JavaHome,
    [string]$PythonExe,
    [string]$CmakeExe,
    [string]$NinjaExe,
    [string]$GitUsrBin,
    [string]$EigenSourcePath,
    [string]$BuildConfig = "Release",
    [string]$AndroidAbi = "arm64-v8a",
    [int]$AndroidApi = 33,
    [string]$BuildDir,
    [switch]$SkipTests,
    [switch]$SkipSubmoduleSync,
    [switch]$CompileNoWarningAsError = $true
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

function Resolve-CommandPath {
    param(
        [Parameter(Mandatory = $true)]
        [string]$CommandName,
        [string[]]$ExtraCandidates = @()
    )

    $command = Get-Command $CommandName -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($command) {
        return $command.Source
    }

    return Get-FirstExistingPath -Candidates $ExtraCandidates
}

function Resolve-GitUsrBin {
    if (-not [string]::IsNullOrWhiteSpace($GitUsrBin)) {
        return $GitUsrBin
    }

    $gitCommand = Get-Command git -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($gitCommand) {
        $gitCommandDir = Split-Path -Parent $gitCommand.Source
        $gitInstallRoot = Split-Path -Parent $gitCommandDir
        $derivedUsrBin = Join-Path $gitInstallRoot "usr\bin"
        if (Test-Path -LiteralPath $derivedUsrBin) {
            return (Resolve-Path -LiteralPath $derivedUsrBin).Path
        }
    }

    return Get-FirstExistingPath -Candidates @(
        (Join-Path ${env:ProgramFiles} "Git\usr\bin"),
        (Join-Path ${env:ProgramFiles(x86)} "Git\usr\bin")
    )
}

$OrtSourceRoot = if ($OrtSourceRoot) {
    $OrtSourceRoot
} else {
    Join-Path $RepoRoot "third_party\onnxruntime-v1.17.1"
}

$AndroidSdkPath = if ($AndroidSdkPath) {
    $AndroidSdkPath
} else {
    Get-FirstExistingPath -Candidates @($env:ANDROID_SDK_ROOT, $env:ANDROID_HOME)
}

$QnnHome = if ($QnnHome) {
    $QnnHome
} else {
    Get-FirstExistingPath -Candidates @(
        $env:QNN_SDK_ROOT,
        $env:QAIRT_ROOT,
        $(if ($AndroidSdkPath) { Join-Path $AndroidSdkPath "qairt\2.46.0.260424" })
    )
}

$AndroidNdkPath = if ($AndroidNdkPath) {
    $AndroidNdkPath
} else {
    Get-FirstExistingPath -Candidates @(
        $env:ANDROID_NDK_ROOT,
        $(if ($AndroidSdkPath) { Join-Path $AndroidSdkPath "ndk\android-ndk-r26c" }),
        $(if ($AndroidSdkPath) { Join-Path $AndroidSdkPath "ndk\26.2.11394342" })
    )
}

$JavaHome = if ($JavaHome) {
    $JavaHome
} else {
    Get-FirstExistingPath -Candidates @($env:JAVA_HOME, $env:JDK_HOME)
}

$PythonExe = if ($PythonExe) {
    $PythonExe
} else {
    Get-FirstExistingPath -Candidates @(
        $(if ($QnnHome) { Join-Path $QnnHome "venv\Scripts\python.exe" })
    )
}

if (-not $PythonExe) {
    $PythonExe = Resolve-CommandPath -CommandName "python"
}

$CmakeExe = if ($CmakeExe) {
    $CmakeExe
} else {
    Resolve-CommandPath -CommandName "cmake" -ExtraCandidates @(
        (Join-Path ${env:ProgramFiles} "Microsoft Visual Studio\2022\Community\Common7\IDE\CommonExtensions\Microsoft\CMake\CMake\bin\cmake.exe"),
        (Join-Path ${env:ProgramFiles} "Microsoft Visual Studio\2022\BuildTools\Common7\IDE\CommonExtensions\Microsoft\CMake\CMake\bin\cmake.exe")
    )
}

$NinjaExe = if ($NinjaExe) {
    $NinjaExe
} else {
    Resolve-CommandPath -CommandName "ninja" -ExtraCandidates @(
        (Join-Path ${env:ProgramFiles} "Microsoft Visual Studio\2022\Community\Common7\IDE\CommonExtensions\Microsoft\CMake\Ninja\ninja.exe"),
        (Join-Path ${env:ProgramFiles} "Microsoft Visual Studio\2022\BuildTools\Common7\IDE\CommonExtensions\Microsoft\CMake\Ninja\ninja.exe")
    )
}

$GitUsrBin = Resolve-GitUsrBin

$EigenSourcePath = if ($EigenSourcePath) {
    $EigenSourcePath
} else {
    Join-Path $RepoRoot "third_party\eigen-e7248b26"
}

$BuildDir = if ($BuildDir) {
    $BuildDir
} else {
    Join-Path $OrtSourceRoot "build\Android-QNN"
}

Assert-PathExists -Path $OrtSourceRoot -Label "ORT source root"
Assert-PathExists -Path $QnnHome -Label "QNN SDK root"
Assert-PathExists -Path $AndroidSdkPath -Label "Android SDK root"
Assert-PathExists -Path $AndroidNdkPath -Label "Android NDK root"
Assert-PathExists -Path $JavaHome -Label "Java home"
Assert-PathExists -Path $PythonExe -Label "Python executable"
Assert-PathExists -Path $CmakeExe -Label "CMake executable"
Assert-PathExists -Path $NinjaExe -Label "Ninja executable"
Assert-PathExists -Path $GitUsrBin -Label "Git usr/bin"
Assert-PathExists -Path $EigenSourcePath -Label "Eigen source path"

$buildBat = Join-Path $OrtSourceRoot "build.bat"
Assert-PathExists -Path $buildBat -Label "ORT build.bat"

$env:PATH = @(
    (Join-Path $JavaHome "bin"),
    (Split-Path -Parent $PythonExe),
    (Split-Path -Parent $CmakeExe),
    (Split-Path -Parent $NinjaExe),
    $GitUsrBin,
    $env:PATH
) -join ";"
$env:JAVA_HOME = $JavaHome
$env:ANDROID_HOME = $AndroidSdkPath
$env:ANDROID_SDK_ROOT = $AndroidSdkPath

Write-Host "Building ONNX Runtime Android QNN package with:"
Write-Host "  ORT source:      $OrtSourceRoot"
Write-Host "  QNN SDK:         $QnnHome"
Write-Host "  Android SDK:     $AndroidSdkPath"
Write-Host "  Android NDK:     $AndroidNdkPath"
Write-Host "  Java home:       $JavaHome"
Write-Host "  Python:          $PythonExe"
Write-Host "  CMake:           $CmakeExe"
Write-Host "  Ninja:           $NinjaExe"
Write-Host "  Eigen source:    $EigenSourcePath"
Write-Host "  ABI:             $AndroidAbi"
Write-Host "  API level:       $AndroidApi"
Write-Host "  Build config:    $BuildConfig"
Write-Host "  Build dir:       $BuildDir"

$arguments = @(
    "--build_shared_lib",
    "--build_java",
    "--android",
    "--config", $BuildConfig,
    "--parallel",
    "--use_qnn",
    "--qnn_home", $QnnHome,
    "--android_sdk_path", $AndroidSdkPath,
    "--android_ndk_path", $AndroidNdkPath,
    "--android_abi", $AndroidAbi,
    "--android_api", "$AndroidApi",
    "--use_preinstalled_eigen",
    "--eigen_path", $EigenSourcePath,
    "--cmake_generator", "Ninja",
    "--build_dir", $BuildDir
)

if ($SkipTests) {
    $arguments += "--skip_tests"
}

if ($SkipSubmoduleSync) {
    $arguments += "--skip_submodule_sync"
}

if ($CompileNoWarningAsError) {
    $arguments += "--compile_no_warning_as_error"
}

& $buildBat @arguments
if ($LASTEXITCODE -ne 0) {
    throw "ORT Android QNN build failed with exit code $LASTEXITCODE"
}

Write-Host "ORT Android QNN build completed."
