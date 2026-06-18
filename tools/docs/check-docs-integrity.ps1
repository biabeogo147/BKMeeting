[CmdletBinding()]
param(
    [string]$RepoRoot
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($RepoRoot)) {
    $scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
    $RepoRoot = Join-Path $scriptDirectory "..\.."
}

function Resolve-NormalizedPath {
    param(
        [string]$Path
    )

    return [System.IO.Path]::GetFullPath($Path)
}

function Get-RelativeDisplayPath {
    param(
        [string]$RootPath,
        [string]$ChildPath
    )

    $normalizedRoot = Resolve-NormalizedPath -Path $RootPath
    $normalizedChild = Resolve-NormalizedPath -Path $ChildPath
    $rootWithSlash = if ($normalizedRoot.EndsWith([System.IO.Path]::DirectorySeparatorChar)) {
        $normalizedRoot
    } else {
        $normalizedRoot + [System.IO.Path]::DirectorySeparatorChar
    }

    $relativeUri = (New-Object System.Uri($rootWithSlash)).MakeRelativeUri((New-Object System.Uri($normalizedChild)))
    return [System.Uri]::UnescapeDataString($relativeUri.ToString()).Replace('/', [System.IO.Path]::DirectorySeparatorChar)
}

function Test-IsWithinRoot {
    param(
        [string]$CandidatePath,
        [string]$RootPath
    )

    $normalizedCandidate = Resolve-NormalizedPath -Path $CandidatePath
    $normalizedRoot = Resolve-NormalizedPath -Path $RootPath

    return $normalizedCandidate.StartsWith($normalizedRoot, [System.StringComparison]::OrdinalIgnoreCase)
}

function Get-CanonicalMarkdownFiles {
    param(
        [string]$RootPath
    )

    $roots = @(
        "README.md",
        "docs/README.md",
        "docs/plans/README.md"
    )

    $directories = @(
        "docs/architecture",
        "docs/qnn",
        "docs/improvement-process",
        "docs/plans/active"
    )

    $files = New-Object System.Collections.Generic.List[string]

    foreach ($relativePath in $roots) {
        $candidate = Join-Path $RootPath $relativePath
        if (Test-Path $candidate) {
            $files.Add((Resolve-NormalizedPath -Path $candidate))
        }
    }

    foreach ($relativePath in $directories) {
        $candidate = Join-Path $RootPath $relativePath
        if (-not (Test-Path $candidate)) {
            continue
        }

        Get-ChildItem -Path $candidate -Filter *.md -Recurse | ForEach-Object {
            $files.Add((Resolve-NormalizedPath -Path $_.FullName))
        }
    }

    return $files | Sort-Object -Unique
}

function Add-Finding {
    param(
        [System.Collections.Generic.List[object]]$List,
        [string]$Severity,
        [string]$File,
        [int]$Line,
        [string]$Message
    )

    $List.Add([pscustomobject]@{
            Severity = $Severity
            File = $File
            Line = $Line
            Message = $Message
        })
}

function Normalize-MarkdownTarget {
    param(
        [string]$Target
    )

    $trimmed = $Target.Trim()
    if ($trimmed.StartsWith("<") -and $trimmed.EndsWith(">")) {
        $trimmed = $trimmed.Substring(1, $trimmed.Length - 2)
    }

    $hashIndex = $trimmed.IndexOf("#")
    if ($hashIndex -ge 0) {
        $trimmed = $trimmed.Substring(0, $hashIndex)
    }

    return $trimmed.Trim()
}

$repoRootPath = Resolve-NormalizedPath -Path $RepoRoot
$canonicalFiles = Get-CanonicalMarkdownFiles -RootPath $repoRootPath
$failures = New-Object System.Collections.Generic.List[object]
$warnings = New-Object System.Collections.Generic.List[object]

$machineSpecificPattern = '(?i)(/abs/path|file://|(?<![A-Za-z0-9])[A-Z]:[\\/]|/[A-Z]:/)'
$markdownLinkPattern = '\[[^\]]+\]\(([^)]+)\)'

foreach ($file in $canonicalFiles) {
    $relativeFile = Get-RelativeDisplayPath -RootPath $repoRootPath -ChildPath $file
    $lines = Get-Content -Path $file

    for ($index = 0; $index -lt $lines.Count; $index++) {
        if ($lines[$index] -match $machineSpecificPattern) {
            Add-Finding -List $failures -Severity "FAIL" -File $relativeFile -Line ($index + 1) -Message "Found machine-specific path content. Replace it with a repo-relative path or placeholder."
        }
    }

    $content = $lines -join "`n"
    foreach ($match in [System.Text.RegularExpressions.Regex]::Matches($content, $markdownLinkPattern)) {
        $rawTarget = $match.Groups[1].Value
        $target = Normalize-MarkdownTarget -Target $rawTarget

        if ([string]::IsNullOrWhiteSpace($target)) {
            continue
        }

        if ($target.StartsWith("#")) {
            continue
        }

        if ($target -match '^(?i)(https?|mailto):') {
            continue
        }

        if ($target -match $machineSpecificPattern) {
            Add-Finding -List $failures -Severity "FAIL" -File $relativeFile -Line 0 -Message "Markdown link target '$target' is machine-specific."
            continue
        }

        $candidatePath = Resolve-NormalizedPath -Path (Join-Path (Split-Path $file -Parent) $target)

        if (-not (Test-IsWithinRoot -CandidatePath $candidatePath -RootPath $repoRootPath)) {
            Add-Finding -List $warnings -Severity "WARNING" -File $relativeFile -Line 0 -Message "External reference '$target' points outside BKMeeting; keep it stable but it is not a failing gate."
            continue
        }

        if (-not (Test-Path $candidatePath)) {
            Add-Finding -List $failures -Severity "FAIL" -File $relativeFile -Line 0 -Message "Missing local markdown target '$target'."
        }
    }
}

Write-Host ("Scanned {0} canonical markdown files under {1}" -f $canonicalFiles.Count, $repoRootPath)

foreach ($warning in $warnings) {
    $location = if ($warning.Line -gt 0) { "{0}:{1}" -f $warning.File, $warning.Line } else { $warning.File }
    Write-Warning ("{0} {1}" -f $location, $warning.Message)
}

foreach ($failure in $failures) {
    $location = if ($failure.Line -gt 0) { "{0}:{1}" -f $failure.File, $failure.Line } else { $failure.File }
    Write-Host ("FAIL {0} {1}" -f $location, $failure.Message) -ForegroundColor Red
}

if ($failures.Count -gt 0) {
    Write-Host ("Integrity check failed with {0} failure(s) and {1} warning(s)." -f $failures.Count, $warnings.Count) -ForegroundColor Red
    exit 1
}

Write-Host ("Integrity check passed with {0} warning(s)." -f $warnings.Count) -ForegroundColor Green
