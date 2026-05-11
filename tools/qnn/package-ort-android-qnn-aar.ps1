[CmdletBinding()]
param(
    [string]$OrtSourceRoot,
    [string]$BuildDir,
    [string]$JavaHome,
    [string]$AndroidSdkPath,
    [int]$MinSdk = 33,
    [int]$TargetSdk = 33,
    [string]$BuildConfig = "Release",
    [string]$AppLibsDir,
    [switch]$StageToApp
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

function Get-AarEntries {
    param(
        [Parameter(Mandatory = $true)]
        [string]$AarPath
    )

    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($AarPath)
    try {
        return @($zip.Entries | ForEach-Object { $_.FullName -replace '\\', '/' })
    } finally {
        $zip.Dispose()
    }
}

function Write-AarFromDirectory {
    param(
        [Parameter(Mandatory = $true)]
        [string]$SourceDirectory,
        [Parameter(Mandatory = $true)]
        [string]$DestinationAar
    )

    $archiveFileStream = [System.IO.File]::Open($DestinationAar, [System.IO.FileMode]::Create)
    try {
        $archive = New-Object System.IO.Compression.ZipArchive($archiveFileStream, [System.IO.Compression.ZipArchiveMode]::Create, $false)
        try {
            Get-ChildItem -LiteralPath $SourceDirectory -Recurse -File | ForEach-Object {
                $relativePath = $_.FullName.Substring($SourceDirectory.Length).TrimStart('\', '/') -replace '\\', '/'
                [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                    $archive,
                    $_.FullName,
                    $relativePath,
                    [System.IO.Compression.CompressionLevel]::Optimal
                ) | Out-Null
            }
        } finally {
            $archive.Dispose()
        }
    } finally {
        $archiveFileStream.Dispose()
    }
}

function Ensure-AarContainsJniLibs {
    param(
        [Parameter(Mandatory = $true)]
        [string]$AarPath,
        [Parameter(Mandatory = $true)]
        [string[]]$NativeLibs
    )

    $entries = Get-AarEntries -AarPath $AarPath
    $missingLibs = @()

    foreach ($nativeLib in $NativeLibs) {
        $expectedEntry = "jni/arm64-v8a/" + [System.IO.Path]::GetFileName($nativeLib)
        if ($entries -notcontains $expectedEntry) {
            $missingLibs += $nativeLib
        }
    }

    if ($missingLibs.Count -eq 0) {
        Write-Host "AAR already contains the expected JNI libraries."
        return
    }

    Write-Host "Injecting missing JNI libraries into AAR:"
    foreach ($nativeLib in $missingLibs) {
        Write-Host "  - $nativeLib"
    }

    $tempRoot = Join-Path ([System.IO.Path]::GetTempPath()) ("ort-aar-" + [System.Guid]::NewGuid().ToString("N"))
    $extractDir = Join-Path $tempRoot "extract"
    New-Item -ItemType Directory -Path $extractDir -Force | Out-Null

    try {
        [System.IO.Compression.ZipFile]::ExtractToDirectory($AarPath, $extractDir)
        $jniDir = Join-Path $extractDir "jni\arm64-v8a"
        New-Item -ItemType Directory -Path $jniDir -Force | Out-Null

        foreach ($nativeLib in $missingLibs) {
            Copy-Item -LiteralPath $nativeLib -Destination (Join-Path $jniDir ([System.IO.Path]::GetFileName($nativeLib))) -Force
        }

        Remove-Item -LiteralPath $AarPath -Force
        Write-AarFromDirectory -SourceDirectory $extractDir -DestinationAar $AarPath
    } finally {
        if (Test-Path -LiteralPath $tempRoot) {
            Remove-Item -LiteralPath $tempRoot -Recurse -Force
        }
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

$OrtSourceRoot = if ($OrtSourceRoot) {
    $OrtSourceRoot
} else {
    Join-Path $RepoRoot "third_party\onnxruntime-v1.17.1"
}

$BuildDir = if ($BuildDir) {
    $BuildDir
} else {
    Join-Path $OrtSourceRoot "build\Android-QNN"
}

$JavaHome = if ($JavaHome) {
    $JavaHome
} else {
    Get-FirstExistingPath -Candidates @($env:JAVA_HOME, $env:JDK_HOME)
}

$AndroidSdkPath = if ($AndroidSdkPath) {
    $AndroidSdkPath
} else {
    Get-FirstExistingPath -Candidates @($env:ANDROID_SDK_ROOT, $env:ANDROID_HOME)
}

$AppLibsDir = if ($AppLibsDir) {
    $AppLibsDir
} else {
    Join-Path $RepoRoot "app\libs"
}

Assert-PathExists -Path $OrtSourceRoot -Label "ORT source root"
Assert-PathExists -Path $BuildDir -Label "ORT build directory"
Assert-PathExists -Path $JavaHome -Label "Java home"
Assert-PathExists -Path $AndroidSdkPath -Label "Android SDK root"

$javaRoot = Join-Path $OrtSourceRoot "java"
$gradlew = Join-Path $javaRoot "gradlew.bat"
$jniLibsDir = Join-Path $BuildDir "$BuildConfig\java\android"
$gradleBuildDir = Join-Path $BuildDir "$BuildConfig\java\build\android"
$headersDir = Join-Path $BuildDir "$BuildConfig\android\headers"
$aarPath = Join-Path $gradleBuildDir "outputs\aar\onnxruntime-release.aar"
$ortCoreLib = Join-Path $BuildDir "$BuildConfig\java\native-lib\ai\onnxruntime\native\android-arm64-v8a\libonnxruntime.so"
$ortJniLib = Join-Path $BuildDir "$BuildConfig\java\native-jni\ai\onnxruntime\native\android-arm64-v8a\libonnxruntime4j_jni.so"

Assert-PathExists -Path $gradlew -Label "Gradle wrapper"
Assert-PathExists -Path $jniLibsDir -Label "JNI libs staging directory"
Assert-PathExists -Path $headersDir -Label "ORT headers directory"
Assert-PathExists -Path $ortCoreLib -Label "ORT core shared library"
Assert-PathExists -Path $ortJniLib -Label "ORT JNI shared library"

$env:PATH = @(
    (Join-Path $JavaHome "bin"),
    $env:PATH
) -join ";"
$env:JAVA_HOME = $JavaHome
$env:ANDROID_HOME = $AndroidSdkPath
$env:ANDROID_SDK_ROOT = $AndroidSdkPath

Write-Host "Packaging ONNX Runtime Android AAR with:"
Write-Host "  ORT source:      $OrtSourceRoot"
Write-Host "  Build dir:       $BuildDir"
Write-Host "  JNI libs dir:    $jniLibsDir"
Write-Host "  Headers dir:     $headersDir"
Write-Host "  Java home:       $JavaHome"
Write-Host "  Android SDK:     $AndroidSdkPath"
Write-Host "  Min SDK:         $MinSdk"
Write-Host "  Target SDK:      $TargetSdk"

Push-Location $javaRoot
try {
    & $gradlew `
        --no-daemon `
        -b build-android.gradle `
        -c settings-android.gradle `
        "-DjniLibsDir=$jniLibsDir" `
        "-DbuildDir=$gradleBuildDir" `
        "-DheadersDir=$headersDir" `
        "-DminSdkVer=$MinSdk" `
        "-DtargetSdkVer=$TargetSdk" `
        clean `
        bundleReleaseAar

    if ($LASTEXITCODE -ne 0) {
        throw "Android AAR packaging failed with exit code $LASTEXITCODE"
    }
} finally {
    Pop-Location
}

Assert-PathExists -Path $aarPath -Label "Packaged ORT AAR"
Ensure-AarContainsJniLibs -AarPath $aarPath -NativeLibs @($ortCoreLib, $ortJniLib)

$entries = Get-AarEntries -AarPath $aarPath
Write-Host "AAR entries after packaging:"
$entries | Where-Object { $_ -like "jni/*" -or $_ -eq "classes.jar" } | ForEach-Object { Write-Host "  $_" }

if ($StageToApp) {
    Assert-PathExists -Path $AppLibsDir -Label "BKMeeting app/libs directory"
    $destinationAar = Join-Path $AppLibsDir ([System.IO.Path]::GetFileName($aarPath))
    Copy-Item -LiteralPath $aarPath -Destination $destinationAar -Force
    Write-Host "Staged AAR to $destinationAar"
}

$hash = Get-FileHash -LiteralPath $aarPath -Algorithm SHA256
Write-Host "AAR ready:"
Write-Host "  Path:   $aarPath"
Write-Host "  SHA256: $($hash.Hash)"
