[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$RunRoot
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

function Get-PercentileValue {
    param(
        [double[]]$Values,
        [double]$Percentile
    )

    $normalized = @($Values)
    if ($null -eq $normalized -or $normalized.Count -eq 0) {
        return 0
    }

    $sorted = @($normalized | Sort-Object)
    $rank = [Math]::Ceiling(($Percentile / 100.0) * $sorted.Count)
    $index = [Math]::Max(0, [Math]::Min($sorted.Count - 1, $rank - 1))
    return [Math]::Round($sorted[$index], 2)
}

function Get-Stats {
    param([double[]]$Values)

    $normalized = @($Values)
    if ($null -eq $normalized -or $normalized.Count -eq 0) {
        return [ordered]@{
            min = 0
            median = 0
            p95 = 0
            max = 0
            mean = 0
        }
    }

    $sorted = @($normalized | Sort-Object)
    return [ordered]@{
        min = [Math]::Round($sorted[0], 2)
        median = Get-PercentileValue -Values $sorted -Percentile 50
        p95 = Get-PercentileValue -Values $sorted -Percentile 95
        max = [Math]::Round($sorted[-1], 2)
        mean = [Math]::Round((($sorted | Measure-Object -Average).Average), 2)
    }
}

function Get-PerPartialMetric {
    param(
        [double]$Numerator,
        [double]$MeaningfulPartialCount
    )

    if ($MeaningfulPartialCount -le 0) {
        return 0
    }
    return [Math]::Round(($Numerator / $MeaningfulPartialCount), 2)
}

function Get-ElapsedMs {
    param(
        [long]$StartMs,
        [long]$EndMs
    )

    if ($StartMs -lt 0 -or $EndMs -lt $StartMs) {
        return -1
    }
    return [double]($EndMs - $StartMs)
}

function Get-JsonMetric {
    param(
        [object]$Json,
        [string]$Name
    )

    if ($null -eq $Json) {
        return 0
    }

    $property = $Json.PSObject.Properties[$Name]
    if ($null -eq $property) {
        return 0
    }

    return [double]$property.Value
}

$runRootPath = (Resolve-Path -Path $RunRoot).Path
$benchmarkFiles = @(Get-ChildItem -Path $runRootPath -Filter "benchmark.json" -Recurse | Sort-Object FullName)
if ($benchmarkFiles.Count -eq 0) {
    throw "No benchmark.json files found under $runRootPath"
}

$runs = @()
foreach ($file in $benchmarkFiles) {
    $json = Get-Content -Path $file.FullName -Raw | ConvertFrom-Json
    $ttfpMs = Get-ElapsedMs -StartMs ([long]$json.runStartedAtMs) -EndMs ([long]$json.firstPartialAtMs)
    $finalMs = Get-ElapsedMs -StartMs ([long]$json.runStartedAtMs) -EndMs ([long]$json.finalResultAtMs)
    $stoppedMs = Get-ElapsedMs -StartMs ([long]$json.runStartedAtMs) -EndMs ([long]$json.stoppedAtMs)

    $runs += [pscustomobject]@{
        runName = Split-Path -Path $file.DirectoryName -Leaf
        benchmarkPath = $file.FullName
        runLabel = [string]$json.runLabel
        ttfpMs = $ttfpMs
        finalMs = $finalMs
        stoppedMs = $stoppedMs
        rawFinalVisibleMs = Get-JsonMetric -Json $json -Name "rawFinalVisibleMs"
        punctuationStartedMs = Get-JsonMetric -Json $json -Name "punctuationStartedMs"
        punctuatedFinalVisibleMs = Get-JsonMetric -Json $json -Name "punctuatedFinalVisibleMs"
        firstPartialTotalMs = [double]$json.firstPartialTotalMs
        firstPartialDecodeSteps = [double]$json.firstPartialDecodeSteps
        firstPartialDecoderSessionRuns = [double]$json.firstPartialDecoderSessionRuns
        firstPartialJoinerSessionRuns = [double]$json.firstPartialJoinerSessionRuns
        partialTotalMsP95 = Get-PercentileValue -Values ([double[]]($json.partialTotalMsSamples | ForEach-Object { [double]$_ })) -Percentile 95
        meaningfulPartialCount = [int]$json.meaningfulPartialCount
        cumulativeValidEncoderSteps = [double]$json.cumulativeValidEncoderSteps
        cumulativeDecodeSteps = [double]$json.cumulativeDecodeSteps
        avgValidStepsPerMeaningfulPartial = Get-PerPartialMetric -Numerator ([double]$json.cumulativeValidEncoderSteps) -MeaningfulPartialCount ([double]$json.meaningfulPartialCount)
        avgDecodeStepsPerMeaningfulPartial = Get-PerPartialMetric -Numerator ([double]$json.cumulativeDecodeSteps) -MeaningfulPartialCount ([double]$json.meaningfulPartialCount)
        decoderSessionRuns = [double]$json.decoderSessionRuns
        joinerSessionRuns = [double]$json.joinerSessionRuns
        partialReuseHitCount = [double]$json.partialReuseHitCount
        partialResumeCount = [double]$json.partialResumeCount
        partialFullDecodeFallbackCount = [double]$json.partialFullDecodeFallbackCount
        resumedDecodeStepsSavedEstimate = [double]$json.resumedDecodeStepsSavedEstimate
        avgSavedStepsPerResume = Get-PerPartialMetric -Numerator ([double]$json.resumedDecodeStepsSavedEstimate) -MeaningfulPartialCount ([double]([Math]::Max(1, [double]$json.partialResumeCount)))
        partialDecodeBacklogMax = [double]$json.partialDecodeBacklogMax
        partialDecodeCoalescedCount = [double]$json.partialDecodeCoalescedCount
        audioChunkCopyMsTotal = Get-JsonMetric -Json $json -Name "audioChunkCopyMsTotal"
        featureExtractMsTotal = Get-JsonMetric -Json $json -Name "featureExtractMsTotal"
        featureExtractCallCount = Get-JsonMetric -Json $json -Name "featureExtractCallCount"
        avgFeatureExtractMsPerCall = Get-PerPartialMetric -Numerator (Get-JsonMetric -Json $json -Name "featureExtractMsTotal") -MeaningfulPartialCount ([double]([Math]::Max(1, (Get-JsonMetric -Json $json -Name "featureExtractCallCount"))))
        featureMaterializeMsTotal = Get-JsonMetric -Json $json -Name "featureMaterializeMsTotal"
        encoderRunMsTotal = Get-JsonMetric -Json $json -Name "encoderRunMsTotal"
        decodeLoopMsTotal = Get-JsonMetric -Json $json -Name "decodeLoopMsTotal"
        tokenDecodeMsTotal = Get-JsonMetric -Json $json -Name "tokenDecodeMsTotal"
        timestampMsTotal = Get-JsonMetric -Json $json -Name "timestampMsTotal"
        postProcessMsTotal = Get-JsonMetric -Json $json -Name "postProcessMsTotal"
        finalTotalMs = Get-JsonMetric -Json $json -Name "finalTotalMs"
        rawFinalTotalMs = Get-JsonMetric -Json $json -Name "rawFinalTotalMs"
        punctuationPromotionMs = Get-JsonMetric -Json $json -Name "punctuationPromotionMs"
        finalPromotionChangedTextCount = Get-JsonMetric -Json $json -Name "finalPromotionChangedTextCount"
        finalPromotionNoopCount = Get-JsonMetric -Json $json -Name "finalPromotionNoopCount"
    }
}

$summary = [ordered]@{
    generatedAt = (Get-Date).ToString("s")
    runRoot = $runRootPath
    runCount = @($runs).Count
    metrics = [ordered]@{
        ttfpMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.ttfpMs }))
        finalMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.finalMs }))
        stoppedMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.stoppedMs }))
        rawFinalVisibleMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.rawFinalVisibleMs }))
        punctuationStartedMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.punctuationStartedMs }))
        punctuatedFinalVisibleMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.punctuatedFinalVisibleMs }))
        firstPartialTotalMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.firstPartialTotalMs }))
        firstPartialDecodeSteps = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.firstPartialDecodeSteps }))
        firstPartialDecoderSessionRuns = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.firstPartialDecoderSessionRuns }))
        firstPartialJoinerSessionRuns = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.firstPartialJoinerSessionRuns }))
        partialTotalMsP95 = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.partialTotalMsP95 }))
        meaningfulPartialCount = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.meaningfulPartialCount }))
        cumulativeValidEncoderSteps = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.cumulativeValidEncoderSteps }))
        cumulativeDecodeSteps = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.cumulativeDecodeSteps }))
        avgValidStepsPerMeaningfulPartial = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.avgValidStepsPerMeaningfulPartial }))
        avgDecodeStepsPerMeaningfulPartial = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.avgDecodeStepsPerMeaningfulPartial }))
        decoderSessionRuns = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.decoderSessionRuns }))
        joinerSessionRuns = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.joinerSessionRuns }))
        partialReuseHitCount = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.partialReuseHitCount }))
        partialResumeCount = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.partialResumeCount }))
        partialFullDecodeFallbackCount = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.partialFullDecodeFallbackCount }))
        resumedDecodeStepsSavedEstimate = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.resumedDecodeStepsSavedEstimate }))
        avgSavedStepsPerResume = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.avgSavedStepsPerResume }))
        partialDecodeBacklogMax = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.partialDecodeBacklogMax }))
        partialDecodeCoalescedCount = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.partialDecodeCoalescedCount }))
        audioChunkCopyMsTotal = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.audioChunkCopyMsTotal }))
        featureExtractMsTotal = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.featureExtractMsTotal }))
        featureExtractCallCount = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.featureExtractCallCount }))
        avgFeatureExtractMsPerCall = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.avgFeatureExtractMsPerCall }))
        featureMaterializeMsTotal = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.featureMaterializeMsTotal }))
        encoderRunMsTotal = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.encoderRunMsTotal }))
        decodeLoopMsTotal = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.decodeLoopMsTotal }))
        tokenDecodeMsTotal = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.tokenDecodeMsTotal }))
        timestampMsTotal = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.timestampMsTotal }))
        postProcessMsTotal = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.postProcessMsTotal }))
        finalTotalMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.finalTotalMs }))
        rawFinalTotalMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.rawFinalTotalMs }))
        punctuationPromotionMs = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.punctuationPromotionMs }))
        finalPromotionChangedTextCount = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.finalPromotionChangedTextCount }))
        finalPromotionNoopCount = Get-Stats -Values ([double[]]($runs | ForEach-Object { $_.finalPromotionNoopCount }))
    }
    runs = $runs
}

$summaryJsonPath = Join-Path -Path $runRootPath -ChildPath "summary.json"
$summaryMdPath = Join-Path -Path $runRootPath -ChildPath "summary.md"

$summary | ConvertTo-Json -Depth 6 | Set-Content -Path $summaryJsonPath -Encoding UTF8

$lines = @(
    "# Android Realtime Benchmark Summary",
    "",
    "- Generated at: $($summary.generatedAt)",
    "- Run root: $runRootPath",
    "- Run count: $($summary.runCount)",
    "",
    "## Key Metrics",
    "",
    "| Metric | Min | Median | P95 | Max | Mean |",
    "| --- | ---: | ---: | ---: | ---: | ---: |"
)

foreach ($metricName in $summary.metrics.Keys) {
    $metric = $summary.metrics[$metricName]
    $lines += "| $metricName | $($metric.min) | $($metric.median) | $($metric.p95) | $($metric.max) | $($metric.mean) |"
}

$lines += ""
$lines += "## Runs"
$lines += ""
$lines += "| Run | TTFP (ms) | Raw Final (ms) | Punctuated Final (ms) | Promotion (ms) | First Partial (ms) | Partial P95 (ms) | Final (ms) | Partial Count | Decode Steps | Resume Count | Decoder Runs | Promotion Changed | Promotion No-op | Avg Decode/Partial |"
$lines += "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |"
foreach ($run in $runs) {
    $lines += "| $($run.runName) | $($run.ttfpMs) | $($run.rawFinalVisibleMs) | $($run.punctuatedFinalVisibleMs) | $($run.punctuationPromotionMs) | $($run.firstPartialTotalMs) | $($run.partialTotalMsP95) | $($run.finalMs) | $($run.meaningfulPartialCount) | $($run.cumulativeDecodeSteps) | $($run.partialResumeCount) | $($run.decoderSessionRuns) | $($run.finalPromotionChangedTextCount) | $($run.finalPromotionNoopCount) | $($run.avgDecodeStepsPerMeaningfulPartial) |"
}

$lines | Set-Content -Path $summaryMdPath -Encoding UTF8

Write-Host "Wrote $summaryJsonPath"
Write-Host "Wrote $summaryMdPath"
