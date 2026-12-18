#Requires -Version 7.4
param(
    [Parameter(Mandatory)][string]$Adb,
    [Parameter(Mandatory)][string]$Serial,
    [switch]$InspectOnly,
    [string]$TestImage
)
$ErrorActionPreference = 'Stop'
$manager = 'org.lsposed.manager'
function Assert-Manager {
    $window = (& $Adb -s $Serial shell dumpsys window) -join "`n"
    $focus = [regex]::Matches($window, 'mCurrentFocus=[^\r\n]+')
    if ($LASTEXITCODE -ne 0 -or $focus.Count -ne 1 -or
        $focus[0].Value -notmatch '\sorg\.lsposed\.manager/org\.lsposed\.manager\.ui\.activity\.MainActivity(?=\s|\})' -or
        $window -notmatch '\bisKeyguardShowing=false\b' -or $window -match '\bisKeyguardShowing=true\b') {
        throw 'LSPosed is not in the foreground'
    }
}

# LSPosed 7954 exposes the navigation tabs but not the module cards to UI Automator.
# Match the text silhouettes from this device. Exclude all version numbers and the status bar.
function Get-RegionSignature($image, $left, $top, $right, $bottom) {
    $bits = [Collections.Generic.List[byte]]::new()
    for ($y=$top; $y -lt $bottom; $y+=3) {
        for ($x=$left; $x -lt $right; $x+=3) {
            $bits.Add([byte]($image.GetPixel($x,$y).R -gt 130))
        }
    }
    [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($bits.ToArray())).Substring(0,20)
}
function Get-ManagerView($image) {
    if ($image.Width -ne 1260 -or $image.Height -ne 2800) { return 'Unknown' }
    $title = Get-RegionSignature $image 85 325 995 450
    if ($title -eq '549BAE66BFA634E23BF3' -and (Get-RegionSignature $image 270 930 860 1022) -eq 'B432DAEF7C26D3967B72') { return 'List' }
    if ($title -ne 'B0F1436624FF02A98759' -or (Get-RegionSignature $image 74 539 644 667) -ne '3C019151137D3EBFFD51') { return 'Unknown' }
    $switch = Get-RegionSignature $image 985 550 1180 664
    if ($switch -eq '993DA215B6EF425ABB7C') { return 'Disabled' }
    if ($switch -eq 'F6BE6DFCD806B5E61A09' -and (Get-RegionSignature $image 266 1003 799 1152) -eq 'C9BF1076F957600F01D6') {
        $tick = $image.GetPixel(1090,1080)
        if ($tick.B -gt 170 -and $tick.R -lt 120) { return 'Enabled' }
    }
    return 'Unknown'
}
if ($TestImage) {
    $bitmap = [Drawing.Bitmap]::FromFile((Resolve-Path -LiteralPath $TestImage).Path)
    try { Get-ManagerView $bitmap } finally { $bitmap.Dispose() }
    return
}
function Read-ManagerCapture([Diagnostics.ProcessStartInfo]$startInfo, [int]$timeoutMs = 10000) {
    $proc = [Diagnostics.Process]::new()
    $proc.StartInfo = $startInfo
    $buffer = [IO.MemoryStream]::new()
    $started = $false
    try {
        $started = $proc.Start()
        $copy = $proc.StandardOutput.BaseStream.CopyToAsync($buffer)
        $capture = [Threading.Tasks.Task]::WhenAll($copy, $proc.WaitForExitAsync())
        if (!$capture.Wait($timeoutMs)) { throw 'Device capture timed out' }
        if ($proc.ExitCode) { throw 'Device capture failed' }
        $buffer.Position = 0
        $bitmap = [Drawing.Bitmap]::new($buffer)
        try { Get-ManagerView $bitmap } finally { $bitmap.Dispose() }
    } finally {
        try {
            if ($started -and !$proc.HasExited) { $proc.Kill() }
        } finally {
            $buffer.Dispose()
            $proc.Dispose()
        }
    }
}
function Read-ManagerView {
    Assert-Manager
    $startInfo = [Diagnostics.ProcessStartInfo]::new($Adb)
    $startInfo.UseShellExecute = $false
    $startInfo.CreateNoWindow = $true
    $startInfo.RedirectStandardOutput = $true
    foreach ($arg in '-s',$Serial,'exec-out','screencap','-p') { $startInfo.ArgumentList.Add($arg) }
    Read-ManagerCapture $startInfo
}
function Invoke-ManagerTap($x,$y,[ref]$attempted) {
    Assert-Manager
    if ($null -ne $attempted) { $attempted.Value = $true }
    & $Adb -s $Serial shell input tap $x $y
    if ($LASTEXITCODE) { throw 'LSPosed tap failed' }
    Start-Sleep -Milliseconds 550
}
function Invoke-ModuleReload($view) {
    if ($view -ne 'Enabled') { throw "Confirm iQOO iOS Theme and SystemUI scope in LSPosed. Detected $view" }
    if ($InspectOnly) { return $view }
    $offAttempted = $false
    try {
        Invoke-ManagerTap 1081 608 ([ref]$offAttempted)
        if ((Read-ManagerView) -ne 'Disabled') { throw 'Cannot confirm OFF. Check module state in LSPosed.' }
        Invoke-ManagerTap 1081 608
        if ((Read-ManagerView) -ne 'Enabled') { throw 'Cannot confirm ON. Check module state in LSPosed.' }
        $offAttempted = $false
    } finally {
        # A tap can reach the phone even when the local command fails. Recheck before any recovery.
        if ($offAttempted) {
            try {
                Start-Sleep -Milliseconds 550
                $fresh = Read-ManagerView
                if ($fresh -eq 'Disabled') {
                    Invoke-ManagerTap 1081 608
                    $fresh = Read-ManagerView
                }
                if ($fresh -ne 'Enabled') { throw "Detected $fresh" }
                Write-Warning 'Reload interrupted. Module enabled and SystemUI scope confirmed.'
            } catch {
                Write-Warning "Reload interrupted. Check module and SystemUI scope manually. $($_.Exception.Message)"
            }
        }
    }
    Write-Host 'LSPosed OFF -> ON, SystemUI checked'
}
if ((& $Adb -s $Serial shell getprop ro.product.name) -ne 'PD2352M' -or
    (& $Adb -s $Serial shell am get-current-user) -ne '0' -or
    !(& $Adb -s $Serial shell dumpsys package $manager | Select-String 'versionCode=7954 ')) { throw 'Unexpected device, profile or LSPosed version' }
& $Adb -s $Serial shell am start -W -n "$manager/.ui.activity.MainActivity" | Out-Null
Start-Sleep -Milliseconds 450
$view = Read-ManagerView
if ($view -eq 'Unknown') {
    $raw = (& $Adb -s $Serial exec-out uiautomator dump /dev/tty) -join ''
    if (!$raw.Contains('</hierarchy>')) { throw 'Missing LSPosed navigation' }
    $xml = [xml]$raw.Substring(0,$raw.IndexOf('</hierarchy>')+12)
    if (!$xml.SelectSingleNode('//node[@package="org.lsposed.manager" and @text="模块" and @bounds="[426,2632][520,2687]"]')) { throw 'Unknown LSPosed layout' }
    Invoke-ManagerTap 473 2658
    $view = Read-ManagerView
}
if ($view -eq 'List') {
    Invoke-ManagerTap 556 994
    $view = Read-ManagerView
}
Invoke-ModuleReload $view
