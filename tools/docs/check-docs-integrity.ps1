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
        "AGENTS.md",
        "model-engineering/README.md",
        "modelassets/README.md"
    )

    $directories = @(
        "docs"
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

        $excludedReportRoot = Resolve-NormalizedPath -Path (Join-Path $RootPath "docs/report")
        Get-ChildItem -Path $candidate -Filter *.md -Recurse | ForEach-Object {
            $resolvedFile = Resolve-NormalizedPath -Path $_.FullName
            if (-not (Test-IsWithinRoot -CandidatePath $resolvedFile -RootPath $excludedReportRoot)) {
                $files.Add($resolvedFile)
            }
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

function Get-MarkdownAnchor {
    param(
        [string]$Target
    )

    $trimmed = $Target.Trim()
    if ($trimmed.StartsWith("<") -and $trimmed.EndsWith(">")) {
        $trimmed = $trimmed.Substring(1, $trimmed.Length - 2)
    }

    $hashIndex = $trimmed.IndexOf("#")
    if ($hashIndex -lt 0 -or $hashIndex -eq ($trimmed.Length - 1)) {
        return ""
    }
    return [System.Uri]::UnescapeDataString($trimmed.Substring($hashIndex + 1)).Trim().ToLowerInvariant()
}

function ConvertTo-MarkdownHeadingAnchor {
    param(
        [string]$Heading
    )

    $withoutFormatting = $Heading -replace '[`*_~]', ''
    $withoutLinks = $withoutFormatting -replace '\[([^\]]+)\]\([^)]+\)', '$1'
    $lettersNumbersSpacesAndHyphens = $withoutLinks -replace '[^\p{L}\p{Nd}\s-]', ''
    return (($lettersNumbersSpacesAndHyphens.Trim().ToLowerInvariant() -replace '\s+', '-') -replace '-+', '-')
}

function Get-MarkdownHeadingAnchors {
    param(
        [string]$Path
    )

    $anchors = New-Object System.Collections.Generic.HashSet[string]
    foreach ($line in Get-Content -Path $Path) {
        if ($line -match '^#{1,6}\s+(.+?)\s*$') {
            $anchor = ConvertTo-MarkdownHeadingAnchor -Heading $Matches[1]
            if (-not [string]::IsNullOrWhiteSpace($anchor)) {
                [void]$anchors.Add($anchor)
            }
        }
    }
    return $anchors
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
        $anchor = Get-MarkdownAnchor -Target $rawTarget

        if ($target -match '^(?i)(https?|mailto):') {
            continue
        }

        if ($target -match $machineSpecificPattern) {
            Add-Finding -List $failures -Severity "FAIL" -File $relativeFile -Line 0 -Message "Markdown link target '$target' is machine-specific."
            continue
        }

        $candidatePath = if ([string]::IsNullOrWhiteSpace($target)) {
            $file
        } else {
            Resolve-NormalizedPath -Path (Join-Path (Split-Path $file -Parent) $target)
        }

        if (-not (Test-IsWithinRoot -CandidatePath $candidatePath -RootPath $repoRootPath)) {
            Add-Finding -List $warnings -Severity "WARNING" -File $relativeFile -Line 0 -Message "External reference '$target' points outside BKMeeting; keep it stable but it is not a failing gate."
            continue
        }

        if (-not (Test-Path $candidatePath)) {
            Add-Finding -List $failures -Severity "FAIL" -File $relativeFile -Line 0 -Message "Missing local markdown target '$target'."
            continue
        }

        if (-not [string]::IsNullOrWhiteSpace($anchor) -and [System.IO.Path]::GetExtension($candidatePath) -eq ".md") {
            $headingAnchors = Get-MarkdownHeadingAnchors -Path $candidatePath
            if (-not $headingAnchors.Contains($anchor)) {
                Add-Finding -List $failures -Severity "FAIL" -File $relativeFile -Line 0 -Message "Missing markdown heading anchor '#$anchor' in '$target'."
            }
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
