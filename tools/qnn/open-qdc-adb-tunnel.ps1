[CmdletBinding(SupportsShouldProcess = $true)]
param(
    [string]$PrivateKeyFile = "<PRIVATE_KEY_FILE>",
    [string]$RemoteHost = "<QDC_SESSION_REMOTE_HOST>",
    [int]$LocalAdbPort = 15037,
    [string]$SshUser = "sshtunnel"
)

$ErrorActionPreference = "Stop"

function Quote-Arg {
    param([string]$Value)
    if ($Value -match '\s') {
        return '"' + $Value.Replace('"', '\"') + '"'
    }
    return $Value
}

$SshCommand = (Get-Command ssh -ErrorAction SilentlyContinue).Source
if (-not $SshCommand) {
    throw "ssh not found on PATH"
}

$ResolvedKeyFile = $PrivateKeyFile
if ($PrivateKeyFile -ne "<PRIVATE_KEY_FILE>") {
    if (-not (Test-Path -LiteralPath $PrivateKeyFile)) {
        throw "Private key file not found: $PrivateKeyFile"
    }
    $ResolvedKeyFile = (Resolve-Path -LiteralPath $PrivateKeyFile).Path
}

$SshArgs = @(
    "-i", $ResolvedKeyFile,
    "-o", "IdentitiesOnly=yes",
    "-o", "StrictHostKeyChecking=accept-new",
    "-o", "ExitOnForwardFailure=yes",
    "-L", ("{0}:{1}:5037" -f $LocalAdbPort, $RemoteHost),
    "-N",
    ("{0}@ssh.qdc.qualcomm.com" -f $SshUser)
)

$FormattedCommand = "& {0} {1}" -f (Quote-Arg $SshCommand), (($SshArgs | ForEach-Object { Quote-Arg $_ }) -join " ")
$AdbCommand = "adb -H 127.0.0.1 -P {0} devices -l" -f $LocalAdbPort

Write-Host "BKMeeting QDC ADB tunnel"
Write-Host ("  Remote host : {0}" -f $RemoteHost)
Write-Host ("  Local port  : {0}" -f $LocalAdbPort)
Write-Host ("  SSH user    : {0}" -f $SshUser)
Write-Host ""
Write-Host "Tunnel command:"
Write-Host ("  {0}" -f $FormattedCommand)
Write-Host ""
Write-Host "After the tunnel is established, verify it with:"
Write-Host ("  {0}" -f $AdbCommand)

if (-not $PSCmdlet.ShouldProcess("QDC tunnel ${RemoteHost}:$LocalAdbPort", "Open SSH local-forward tunnel")) {
    return
}

if ($PrivateKeyFile -eq "<PRIVATE_KEY_FILE>" -or $RemoteHost -eq "<QDC_SESSION_REMOTE_HOST>") {
    throw "Provide a real -PrivateKeyFile and -RemoteHost before opening the QDC tunnel."
}

& $SshCommand @SshArgs
exit $LASTEXITCODE
