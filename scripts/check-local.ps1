#Requires -Version 7.0
$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$source = Join-Path $root 'app/src/main/java'
$output = Join-Path $root 'build/local-checks'
$checks = 'LayoutCheck', 'PageMotionCheck', 'PanelEditCheck', 'PanelGeometryCheck', 'SimLabelsCheck', 'SurfaceStateCheck'
$files = foreach ($check in $checks) { Join-Path $PSScriptRoot "$check.java" }

$bin = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin' }
$suffix = if ($IsWindows) { '.exe' } else { '' }
if ($bin -and (Test-Path -LiteralPath "$bin/javac$suffix" -PathType Leaf) -and
        (Test-Path -LiteralPath "$bin/java$suffix" -PathType Leaf)) {
    $javac = "$bin/javac$suffix"
    $java = "$bin/java$suffix"
} else {
    $javac = (Get-Command javac -CommandType Application | Select-Object -First 1).Source
    $java = (Get-Command java -CommandType Application | Select-Object -First 1).Source
}

New-Item -ItemType Directory -Force -Path $output | Out-Null
& $javac --release 17 -encoding UTF-8 -proc:none -sourcepath $source -d $output @files
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

foreach ($check in $checks) {
    Write-Host "Running $check"
    & $java -ea -cp $output "com.iqoo.iostheme.$check"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
Write-Host "All $($checks.Count) local checks passed."
