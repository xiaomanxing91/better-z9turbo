#Requires -Version 7.4
[CmdletBinding()]
param(
    [switch]$VerifyOnly,
    [switch]$Reload,
    [switch]$Build,
    [string]$Sdk = 'D:\_sdk\android-sdk',
    [string]$Gradle = 'D:\_sdk\gradle-8.14.2\bin\gradle.bat',
    [ValidateRange(1, 86400)][int]$UnlockTimeoutSec = 600
)
$ErrorActionPreference = 'Stop'
$timer = [Diagnostics.Stopwatch]::StartNew()
$deployScript = $PSCommandPath
$root = Split-Path -Parent $PSScriptRoot
$apk = Join-Path $root 'app/build/outputs/apk/debug/app-debug.apk'
$adb = Join-Path $Sdk 'platform-tools/adb.exe'
$app = 'com.iqoo.iostheme'
$deadlineMs = $null
$timing = @{ stage = $null; start = 0L; values = [ordered]@{} }
$hash = $null
function Write-Stage($message) { Write-Host ('[{0:n1}s] {1}' -f $timer.Elapsed.TotalSeconds,$message) }
function Set-DeployStage($name) {
    $now = $timer.ElapsedMilliseconds
    if ($timing.stage) { $timing.values[$timing.stage] += $now - $timing.start }
    $timing.stage = $name
    $timing.start = $now
}
function Write-DeploySummary {
    Set-DeployStage $null
    $parts = @(foreach ($entry in $timing.values.GetEnumerator()) {
        '{0}={1:F2}s' -f $entry.Key, ($entry.Value / 1000)
    })
    if ($hash) { $parts += "SHA-256=$($hash.Substring(0,8))" }
    Write-Host ("Timing " + ($parts -join ' ') + (' total={0:F2}s' -f ($timer.ElapsedMilliseconds / 1000)))
}
function Invoke-AdbCheck {
    $installing = $args[2] -eq 'install'
    $timeout = if ($installing) { 300000 } else { 15000 }
    if ($null -ne $deadlineMs) { $timeout = [Math]::Min([long]$timeout, $deadlineMs - $timer.ElapsedMilliseconds) }
    if ($timeout -le 0) { throw 'Device check timed out' }
    $watch = [Diagnostics.Stopwatch]::StartNew()
    $process = [Diagnostics.Process]::new()
    try {
        $process.StartInfo.FileName = $adb
        $process.StartInfo.UseShellExecute = $false
        $process.StartInfo.CreateNoWindow = $true
        $process.StartInfo.RedirectStandardOutput = $true
        $process.StartInfo.StandardOutputEncoding = [Text.Encoding]::UTF8
        foreach ($arg in $args) { $process.StartInfo.ArgumentList.Add($arg) }
        $null = $process.Start()
        $stdout = $process.StandardOutput.ReadToEndAsync()
        if (!$process.WaitForExit([int]$timeout)) {
            $process.Kill()
            if ($installing) { throw 'Install/authorization timed out after 300s. Check installation status before retrying.' }
            throw 'ADB check timed out'
        }
        $remaining = [Math]::Max(0L, $timeout - $watch.ElapsedMilliseconds)
        if (!$stdout.Wait([int]$remaining)) { throw 'ADB output timed out' }
        $text = $stdout.GetAwaiter().GetResult()
        if ($process.ExitCode -ne 0) {
            if ('pidof' -in $args -and $process.ExitCode -eq 1 -and !$text) { return }
            throw "ADB check failed (exit $($process.ExitCode))"
        }
        if ($text) { $text.TrimEnd("`r", "`n") -split '\r?\n' }
    } finally { $process.Dispose() }
}
function Invoke-Device {
    Invoke-AdbCheck -s $serial @args
}
function Get-UiPid {
    $value = Invoke-Device shell pidof com.android.systemui
    if ($value -is [string] -and $value -match '^\d+$') { return $value }
}
function Get-PhoneWindow { (Invoke-Device shell dumpsys window) -join "`n" }
function Test-Unlocked {
    $window = Get-PhoneWindow
    return $window -match '\bisKeyguardShowing=false\b' -and $window -notmatch '\bisKeyguardShowing=true\b'
}
function Wait-Unlocked([bool]$restarted = $false, [switch]$BeforeDeploy) {
    Set-DeployStage 'unlock'
    $deadlineMs = $timer.ElapsedMilliseconds + 1000L * $UnlockTimeoutSec
    $clearSince = $null
    $prompted = $false
    do {
        try { $unlocked = Test-Unlocked } catch {
            if ($timer.ElapsedMilliseconds -lt $deadlineMs) { throw }
            break
        }
        if ($unlocked) {
            if ($null -eq $clearSince) { $clearSince = $timer.ElapsedMilliseconds }
            if ((!$restarted -and !$prompted) -or $timer.ElapsedMilliseconds - $clearSince -ge 2000) { return }
        } else {
            $clearSince = $null
            if (!$prompted) {
                Write-Stage "Unlock on the phone to continue. Waiting up to ${UnlockTimeoutSec}s."
                $prompted = $true
            }
        }
        $remaining = $deadlineMs - $timer.ElapsedMilliseconds
        if ($remaining -gt 0) { Start-Sleep -Milliseconds ([Math]::Min(500L, $remaining)) }
    } while ($timer.ElapsedMilliseconds -lt $deadlineMs)
    $resume = if (!$BeforeDeploy) { '-VerifyOnly ' } elseif ($Reload) { '-Reload ' } else { '' }
    $resume += "-UnlockTimeoutSec $UnlockTimeoutSec"
    if ($Sdk) { $resume += " -Sdk '$($Sdk.Replace("'", "''"))'" }
    throw "Screen locked or unstable after ${UnlockTimeoutSec}s. After unlocking, run pwsh -NoProfile -File '$($deployScript.Replace("'", "''"))' $resume"
}
function Get-InstalledHash {
    $path = Invoke-Device shell pm path --user 0 $app
    if ($path -notmatch '^package:(/data/app/[a-zA-Z0-9_~=./-]+/base\.apk)$') { throw 'Expected existing theme installation' }
    $line = Invoke-Device shell sha256sum $Matches[1]
    if ($line -notmatch '^([a-fA-F0-9]{64})\s') { throw 'Cannot check installed APK' }
    $Matches[1]
}
function Get-ModuleState($processId) {
    $path = Invoke-Device shell "su -c 'ls -t /data/adb/lspd/log/modules_*.log | head -1'"
    if ($path -notmatch '^/data/adb/lspd/log/modules_[a-zA-Z0-9_.:+-]+\.log$') { throw 'No LSPosed module log' }
    $packageInfo = (Invoke-Device shell dumpsys package $app) -join "`n"
    if ($packageInfo -notmatch 'lastUpdateTime=(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d)') { throw 'Missing installation timestamp' }
    $updated = $Matches[1].Replace(' ','T')
    $lines = Invoke-Device shell "su -c 'tail -n 1500 $path | grep IQOO-iOS || true'"
    $prefix = "^\[ (\S+)\s+\d+:\s*${processId}:.*\(com\.android\.systemui\)\[com\.iqoo\.iostheme,.* IQOO-iOS (?:\[Phase1-v${version}\] (.*)|(connection surface could not .+))$"
    foreach ($line in $lines) {
        if ($line -match $prefix -and $Matches[1] -ge $updated) { $Matches[2] ?? $Matches[3] }
    }
}
function Test-Loaded($markers) {
    return ('all hooks registered' -in $markers -and 'home battery drawn' -in $markers -and 'home clock styled' -in $markers)
}
function Test-ReloadRequired($same, $current) {
    if ($VerifyOnly) { return $false }
    if ($Reload -or !$same) { return $true }
    # Home markers can arrive only after unlock. Require them at acceptance, not on retry.
    return 'all hooks registered' -notin @(Get-ModuleState $current)
}
function Confirm-Deployment($current, [bool]$restarted) {
    Set-DeployStage 'verify'
    $deadlineMs = $timer.ElapsedMilliseconds + 45000
    $unlockChecked = $false
    $warned = [Collections.Generic.HashSet[string]]::new()
    do {
        if ((Get-UiPid) -ne $current) { throw 'SystemUI PID changed again' }
        $markers = @(Get-ModuleState $current)
        foreach ($marker in $markers) {
            if ($marker -match '^connection surface could not restore group color\b') {
                throw "Module failure: $marker"
            } elseif ($marker -match '^connection surface could not ') {
                if ($warned.Add($marker)) { Write-Warning "SystemUI ${current}: $marker" }
            } elseif ($marker -match 'registration failures=|hook failed |\bfailed:') {
                throw "Module failure: $marker"
            }
        }
        if (!$unlockChecked -and 'all hooks registered' -in $markers) {
            $beforeUnlock = $timer.ElapsedMilliseconds
            Wait-Unlocked $restarted
            Set-DeployStage 'verify'
            $deadlineMs += $timer.ElapsedMilliseconds - $beforeUnlock
            $unlockChecked = $true
            # Discard the pre-unlock snapshot, even if all three markers were present.
            continue
        }
        if ($unlockChecked -and (Test-Loaded $markers)) {
            if ((Get-InstalledHash) -ne $hash -or !(Test-Unlocked) -or (Get-UiPid) -ne $current) {
                throw 'State changed during verification'
            }
            if ($timer.ElapsedMilliseconds -ge $deadlineMs) { break }
            Write-Stage "PASS v$version startup only: SystemUI $current, APK SHA-256, hooks, clock, battery, unlocked; connection material not verified"
            return
        }
        Start-Sleep -Milliseconds 650
    } while ($timer.ElapsedMilliseconds -lt $deadlineMs)
    throw 'No current module startup evidence. Check LSPosed, then use -VerifyOnly.'
}
function Invoke-ThemeButton([string]$label) {
    $raw = (Invoke-Device exec-out uiautomator dump /dev/tty) -join ''
    if (!$raw.Contains('</hierarchy>')) { throw 'Cannot inspect theme UI' }
    $xml = [xml]$raw.Substring(0,$raw.IndexOf('</hierarchy>')+12)
    $node = $xml.SelectSingleNode("//node[@package='$app' and @text='$label' and @enabled='true' and @clickable='true']")
    if (!$node -or $node.bounds -notmatch '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$') { throw "Missing $label" }
    $x = [int](([int]$Matches[1]+[int]$Matches[3])/2)
    $y = [int](([int]$Matches[2]+[int]$Matches[4])/2)
    if ((Get-PhoneWindow) -notmatch 'mCurrentFocus=.*com\.iqoo\.iostheme/') { throw 'Theme lost focus' }
    Invoke-Device shell input tap $x $y
}

try {
if ($VerifyOnly -and ($Reload -or $Build)) { throw 'VerifyOnly cannot build or reload' }
if ($Build) {
    Set-DeployStage 'build'
    & pwsh -NoProfile -File "$PSScriptRoot/check-local.ps1"
    if ($LASTEXITCODE) { throw 'Local checks failed' }
    & $Gradle -p $root assembleDebug --offline -q
    if ($LASTEXITCODE) { throw 'Build failed' }
}
Set-DeployStage 'preflight'
$devices = @(Invoke-AdbCheck devices -l | Where-Object { $_ -match '^\S+\s+device\s+' })
if ($devices.Count -ne 1 -or $devices[0] -notmatch '^(\S+)\s+device\s+.*product:PD2352M\s+model:V2352GA\s') { throw 'Connect one authorized PD2352M' }
$serial = $Matches[1]
if ((Invoke-Device shell am get-current-user) -ne '0') { throw 'Owner profile required' }
$packageLine = & "$Sdk/build-tools/36.0.0/aapt.exe" dump badging $apk | Select-String '^package:'
if ("$packageLine" -notmatch "^package: name='com\.iqoo\.iostheme' versionCode='(\d+)' ") { throw 'Unexpected APK' }
$version = $Matches[1]
$hash = (Get-FileHash $apk).Hash
$same = (Get-InstalledHash) -eq $hash
if ($VerifyOnly -and !$same) { throw 'Local and installed APK differ' }
$current = Get-UiPid
if (!$current) { throw 'SystemUI not running' }
Write-Stage "v$version, SystemUI $current, same APK = $same"
$restarted = $false
if (Test-ReloadRequired $same $current) {
    Wait-Unlocked -BeforeDeploy
    if (!$same) {
        Set-DeployStage 'install+authorization'
        Write-Stage 'Installing. Confirm one-time authorization on the phone if prompted.'
        $result = Invoke-Device install -r $apk
        if ('Success' -notin $result -or (Get-InstalledHash) -ne $hash) { throw 'Install verification failed' }
    }
    Set-DeployStage 'reload'
    Write-Stage 'Reloading iQOO iOS Theme in LSPosed'
    & "$PSScriptRoot/reload-module.ps1" -Adb $adb -Serial $serial
    Set-DeployStage 'restart'
    Write-Stage 'Restarting SystemUI via the theme app'
    Invoke-Device shell am start -W -n "$app/.MainActivity" | Out-Null
    Invoke-ThemeButton '重启系统界面'
    $previous = Get-UiPid
    if (!$previous) { throw 'Missing SystemUI PID before restart' }
    Invoke-ThemeButton '确认重启'
    $deadlineMs = $timer.ElapsedMilliseconds + 35000
    do {
        Start-Sleep -Milliseconds 500
        $current = Get-UiPid
        if ($current -and $current -ne $previous) { break }
    } while ($timer.ElapsedMilliseconds -lt $deadlineMs)
    if (!$current -or $current -eq $previous) { throw 'SystemUI restart not confirmed' }
    $deadlineMs = $null
    $restarted = $true
    Write-Stage "SystemUI $previous -> $current"
}
Confirm-Deployment $current $restarted
} finally { Write-DeploySummary }
