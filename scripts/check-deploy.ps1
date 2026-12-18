#Requires -Version 7.4
# Load only function definitions. Never run the deployment entry point.
$ErrorActionPreference = 'Stop'
$errors = $null
$ast = [Management.Automation.Language.Parser]::ParseFile((Join-Path $PSScriptRoot 'deploy.ps1'), [ref]$null, [ref]$errors)
if ($errors) { throw ($errors -join "`n") }
foreach ($statement in $ast.EndBlock.Statements) {
    if ($statement -is [Management.Automation.Language.FunctionDefinitionAst]) {
        . ([scriptblock]::Create($statement.Extent.Text))
    }
}

function Assert-Check($ok, $name) { if (!$ok) { throw "Failed $name" } }
$hash = 'a' * 64
$version = '43'
$serial = 'offline'
$app = 'com.iqoo.iostheme'
$deployScript = $ast.Extent.File
$Sdk = 'C:\offline sdk'
$UnlockTimeoutSec = ($ast.ParamBlock.Parameters | Where-Object { $_.Name.VariablePath.UserPath -eq 'UnlockTimeoutSec' }).DefaultValue.SafeGetValue()
Assert-Check ($UnlockTimeoutSec -eq 600) 'default unlock timeout'
function Write-Stage($message) { if ($message -like 'PASS *') { $state.pass = $message } }
function Write-Warning($message) { $state.warnings.Add($message) }
function Start-Sleep($Milliseconds) {
    $timer.ElapsedMilliseconds += $Milliseconds
    if ($timer.ElapsedMilliseconds -gt 46000 + 1000L * $UnlockTimeoutSec) { throw 'Exceeded verification budget' }
}
function Invoke-Device {
    switch -Wildcard ($args -join ' ') {
        'shell pidof *' {
            if ($scenario -eq 'pid' -and $state.logs -ge 2) { return '456' }
            return '123'
        }
        'shell dumpsys window' {
            $state.windows++
            if ($scenario -eq 'retry' -and $state.windows -le 2) { return 'isKeyguardShowing=true' }
            if ($scenario -eq 'locked' -or ($scenario -eq 'transient' -and $state.windows -eq 2) -or
                ($scenario -eq 'late-lock' -and $state.logs -ge 2)) { return 'isKeyguardShowing=true' }
            if ($scenario -eq 'ambiguous') { return 'isKeyguardShowing=false isKeyguardShowing=true' }
            return 'isKeyguardShowing=false'
        }
        'shell pm path *' { return 'package:/data/app/theme/base.apk' }
        'shell sha256sum *' {
            if ($scenario -eq 'hash') { return ('b' * 64 + '  base.apk') }
            return "$hash  base.apk"
        }
        'shell dumpsys package *' { return 'lastUpdateTime=2026-12-17 10:00:00' }
        'shell su *ls -t *' { return '/data/adb/lspd/log/modules_1.log' }
        'shell su *tail *' {
            $state.logs++
            $prefix = '[ 2026-12-17T10:01:05 1000: 123: (com.android.systemui)[com.iqoo.iostheme,43] IQOO-iOS [Phase1-v43] '
            $surface = $prefix.Replace('[Phase1-v43] ', 'connection surface ')
            $attach = 'could not attach native group background: NoSuchMethodError'
            $restore = 'could not restore group color: IllegalStateException'
            switch ($scenario) {
                'stale-hooks' {
                    $prefix.Replace(' 123:', ' 1234:') + 'all hooks registered'
                    $prefix.Replace('10:01:05', '09:59:59') + 'all hooks registered'
                    $prefix.Replace('Phase1-v43','Phase1-v42') + 'all hooks registered'
                    return
                }
                'material-warning' {
                    $surface + $attach
                    $surface + 'could not update native material: failed: test'
                    $surface + 'could not size native material: NoSuchMethodError'
                }
                'material-fatal' { if ($state.logs -ge 2) { $surface + $restore } }
                'material-field' { $surface + 'using group background field' }
                'old-pid' {
                    $surface.Replace(' 123:', ' 1234:') + $restore
                    $surface.Replace(' 123:', ' 999:') + $attach
                }
                'old-install' {
                    $surface.Replace('10:01:05', '09:59:59.999') + $restore
                    $surface.Replace('10:01:05', '09:59:59.999') + $attach
                }
                'material-only' {
                    $surface + 'all hooks registered'
                    $surface + 'home battery drawn'
                    $surface + 'home clock styled'
                    return
                }
            }
            $prefix + 'all hooks registered'
            if ($scenario -eq 'retry' -and $state.windows -eq 0) { return }
            if ($scenario -eq 'missing') { return }
            $prefix + 'home battery drawn'
            $prefix + 'home clock styled'
            if ($scenario -eq 'failure') { $prefix + 'network icon failed: IllegalStateException' }
            if ($scenario -eq 'late-error' -and $state.logs -ge 2) { $prefix + 'hook failed Test.method' }
            if ($scenario -eq 'registration') { $prefix + 'registration failures=1' }
            $prefix.Replace(' 123:', ' 999:') + 'hook failed unrelated'
            return
        }
        default { throw "Unexpected command $args" }
    }
}

function Test-Scenario($scenario, $expected, $restarted = $true) {
    $timer = @{ ElapsedMilliseconds = 0L }
    $timing = @{ stage = $null; start = 0L; values = [ordered]@{} }
    $state = @{ logs = 0; windows = 0; pass = ''; warnings = [Collections.Generic.List[string]]::new() }
    $failure = ''
    try { Confirm-Deployment '123' $restarted } catch { $failure = $_.Exception.Message }
    Assert-Check ($failure -like $expected -and [bool]$state.pass -eq (!$expected)) "$scenario ($failure)"
    if ($scenario -eq 'material-warning') {
        Assert-Check ($state.warnings.Count -eq 3) 'one warning per distinct surface problem across polls'
        foreach ($action in 'attach','update','size') {
            Assert-Check ($state.warnings -like "*connection surface could not $action *") "warning for $action"
        }
    } else { Assert-Check ($state.warnings.Count -eq 0) "$scenario unexpected warning" }
    if (!$expected) {
        Assert-Check ($state.logs -eq 2) 'fresh log snapshot'
        Assert-Check ($state.pass -like 'PASS *startup*connection material not verified*') 'startup-only result'
    }
    if ($scenario -eq 'transient') { Assert-Check ($timer.ElapsedMilliseconds -ge 3000) 'reset stable interval' }
    if ($scenario -eq 'locked') {
        Assert-Check ($timer.ElapsedMilliseconds -eq 600000 -and $failure -like '*-VerifyOnly -UnlockTimeoutSec 600*') 'unlock timeout and resume'
    }
    if ($scenario -eq 'missing') {
        Assert-Check ($state.windows -eq 5 -and $timer.ElapsedMilliseconds -lt 48000) 'one unlock wait only'
    }
    Write-Host "PASS $scenario"
}
function Test-DeploymentRetry {
    $timer = @{ ElapsedMilliseconds = 0L }
    $timing = @{ stage = $null; start = 0L; values = [ordered]@{} }
    $state = @{ logs = 0; windows = 0; pass = '' }
    $scenario = 'locked'
    $UnlockTimeoutSec = 6
    $Reload = $true
    $failure = ''
    try { Confirm-Deployment '123' $true } catch { $failure = $_.Exception.Message }
    Assert-Check ($failure -like '*-VerifyOnly -UnlockTimeoutSec 6 *' -and $failure -notlike '*-Reload*') 'no forced reload after restart timeout'
    $summary = Write-DeploySummary 6>&1
    Assert-Check ("$summary" -match 'unlock=6[.,]00s' -and "$summary" -match 'total=6[.,]00s') "timeout summary $summary"

    $timer.ElapsedMilliseconds = 0L
    $timing.values.Clear()
    $state.logs = $state.windows = 0
    $scenario = 'retry'
    $Reload = $false
    $VerifyOnly = $false
    Assert-Check (!(Test-ReloadRequired $true '123')) 'registered with no home markers must not restart'
    Confirm-Deployment '123' $false
    Assert-Check ($state.pass -and $state.logs -eq 3 -and $state.windows -eq 8) 'retry waits for stable unlock and rereads home markers'
    $summary = Write-DeploySummary 6>&1
    Assert-Check ("$summary" -match 'unlock=3[.,]00s' -and "$summary" -match 'SHA-256=aaaaaaaa total=' -and
        "$summary" -notmatch 'build=|install|reload=|restart=') "retry summary $summary"
    $Reload = $true
    Assert-Check (Test-ReloadRequired $true '123') 'explicit reload'
    $Reload = $false
    Assert-Check (Test-ReloadRequired $false '123') 'changed hash'
    $scenario = 'stale-hooks'
    Assert-Check (Test-ReloadRequired $true '123') 'stale hooks cannot suppress reload'
    $VerifyOnly = $true
    Assert-Check (!(Test-ReloadRequired $true '123')) 'verify-only cannot reload'
    Write-Host 'PASS retry without restart, timing, explicit reload, changed APK, stale hooks, verify-only'
}
function Test-UnlockResume {
    $timer = @{ ElapsedMilliseconds = 0L }
    $timing = @{ stage = $null; start = 0L; values = [ordered]@{} }
    $state = @{ windows = 0 }
    $scenario = 'locked'
    $UnlockTimeoutSec = 4
    $Reload = $true
    $failure = ''
    try { Wait-Unlocked -BeforeDeploy } catch { $failure = $_.Exception.Message }
    Assert-Check ($timer.ElapsedMilliseconds -eq 4000 -and $failure -like "*-Reload -UnlockTimeoutSec 4 -Sdk '$Sdk'" -and $failure -notlike '*-VerifyOnly*') "preflight resume $failure"
    Write-Host 'PASS custom unlock timeout and pre-deployment resume'
}
Test-DeploymentRetry
Test-UnlockResume
Test-Scenario 'material-warning' ''
Test-Scenario 'material-fatal' 'Module failure: connection surface could not restore group color*'
Test-Scenario 'material-field' ''
Test-Scenario 'old-pid' ''
Test-Scenario 'old-install' ''
Test-Scenario 'material-only' 'No current module startup evidence*'
Test-Scenario 'verify' '' $false
Test-Scenario 'transient' ''
Test-Scenario 'failure' 'Module failure: network icon failed:*'
Test-Scenario 'registration' 'Module failure: registration failures=*'
Test-Scenario 'late-error' 'Module failure: hook failed *'
Test-Scenario 'missing' 'No current module startup evidence*'
Test-Scenario 'locked' 'Screen locked*'
Test-Scenario 'ambiguous' 'Screen locked*'
Test-Scenario 'late-lock' 'State changed*'
Test-Scenario 'hash' 'State changed*'
Test-Scenario 'pid' 'State changed*'

# Exercise process handling with a local PowerShell child in place of adb.
$adb = (Get-Command pwsh -CommandType Application | Select-Object -First 1).Source
$deadlineMs = $null
$lines = @(Invoke-AdbCheck -NoProfile -Command 'Write-Output "first line" "second line"')
Assert-Check ($lines.Count -eq 2 -and $lines[0] -eq 'first line' -and $lines[1] -eq 'second line') 'stdout'
$failure = ''
try { Invoke-AdbCheck -NoProfile -Command 'exit 7' } catch { $failure = $_.Exception.Message }
Assert-Check ($failure -eq 'ADB check failed (exit 7)') 'exit code'
Write-Host 'PASS subprocess output and exit code'
$timer = [Diagnostics.Stopwatch]::StartNew()
$deadlineMs = 300L
$failure = ''
try { Invoke-AdbCheck -NoProfile -Command 'Start-Sleep -Seconds 10' } catch { $failure = $_.Exception.Message }
Assert-Check ($failure -eq 'ADB check timed out' -and $timer.ElapsedMilliseconds -lt 5000) "timeout ($failure)"
Write-Host 'PASS subprocess timeout'
