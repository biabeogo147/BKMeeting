[CmdletBinding()]
param(
    [string]$OrtSourceRoot = "D:\DS-AI\BKMeeting-Research\BKMeeting\third_party\onnxruntime-v1.17.1",
    [string]$QnnHome = "D:\dev\android_sdk\qairt\2.46.0.260424",
    [string]$AndroidSdkPath = "D:\dev\android_sdk",
    [string]$AndroidNdkPath = "D:\dev\android_sdk\ndk\30.0.14904198",
    [string]$JavaHome = "D:\dev\jdk-17.0.12",
    [string]$PythonExe = "D:\dev\android_sdk\qairt\2.46.0.260424\venv\Scripts\python.exe",
    [string]$CmakeExe = "C:\Program Files\Microsoft Visual Studio\2022\Community\Common7\IDE\CommonExtensions\Microsoft\CMake\CMake\bin\cmake.exe",
    [string]$NinjaExe = "C:\Program Files\Microsoft Visual Studio\2022\Community\Common7\IDE\CommonExtensions\Microsoft\CMake\Ninja\ninja.exe",
    [string]$GitUsrBin = "C:\Program Files\Git\usr\bin",
    [string]$EigenSourcePath = "D:\DS-AI\BKMeeting-Research\BKMeeting\third_party\eigen-e7248b26",
    [string]$BuildConfig = "Release",
    [string]$AndroidAbi = "arm64-v8a",
    [int]$AndroidApi = 33,
    [string]$BuildDir = "D:\DS-AI\BKMeeting-Research\BKMeeting\third_party\onnxruntime-v1.17.1\build\Android-QNN",
    [switch]$SkipTests,
    [switch]$SkipSubmoduleSync,
    [switch]$CompileNoWarningAsError = $true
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
