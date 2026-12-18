#Requires -Version 7.0
[CmdletBinding()]
param(
    [string]$Gradle = 'D:\_sdk\gradle-8.14.2\bin\gradle.bat',
    [switch]$Build
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$apk = Join-Path $root 'app/build/outputs/apk/debug/app-debug.apk'
$gradleFile = Join-Path $root 'app/build.gradle'
$checks = @(
    (Join-Path $PSScriptRoot 'deploy.ps1'),
    (Join-Path $PSScriptRoot 'reload-module.ps1'),
    (Join-Path $PSScriptRoot 'check-deploy.ps1')
)

function Assert-Preflight([bool]$condition, [string]$message) {
    if (!$condition) { throw "Preflight failed: $message" }
}

Write-Host 'Preflight runs without ADB and does not inspect device state.'
Assert-Preflight (Test-Path -LiteralPath $Gradle -PathType Leaf) "Gradle not found at $Gradle"
Assert-Preflight (Test-Path -LiteralPath $gradleFile -PathType Leaf) "Gradle project file not found at $gradleFile"
$projectGradle = Get-Content -LiteralPath $gradleFile -Raw
Assert-Preflight ($projectGradle -match '(?m)^\s*versionCode\s*=\s*(\d+)\s*$') 'versionCode missing from app/build.gradle'
$expectedVersion = $Matches[1]
foreach ($script in $checks) {
    $tokens = $null
    $errors = $null
    [Management.Automation.Language.Parser]::ParseFile($script, [ref]$tokens, [ref]$errors) | Out-Null
    Assert-Preflight (!$errors) "PowerShell syntax error in $(Split-Path -Leaf $script)"
    Write-Host ("PASS syntax {0}" -f (Split-Path -Leaf $script))
}

if ($Build -or !(Test-Path -LiteralPath $apk -PathType Leaf)) {
    & pwsh -NoProfile -File (Join-Path $PSScriptRoot 'check-local.ps1')
    Assert-Preflight ($LASTEXITCODE -eq 0) 'local checks failed'
    & $Gradle -p $root assembleDebug --offline -q
    Assert-Preflight ($LASTEXITCODE -eq 0) 'offline assembleDebug failed'
}

Assert-Preflight (Test-Path -LiteralPath $apk -PathType Leaf) "APK not found at $apk"
$hash = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
$size = (Get-Item -LiteralPath $apk).Length
Assert-Preflight ($size -gt 0) 'APK is empty'
$aapt = Join-Path (Split-Path $Gradle -Parent | Split-Path -Parent | Split-Path -Parent) 'android-sdk/build-tools/36.0.0/aapt.exe'
if (Test-Path -LiteralPath $aapt -PathType Leaf) {
    $badging = & $aapt dump badging $apk
    Assert-Preflight ("$badging" -match "package: name='com\.iqoo\.iostheme' versionCode='$expectedVersion'") "APK identity/version mismatch, expected versionCode=$expectedVersion"
    Write-Host "PASS APK package com.iqoo.iostheme versionCode=$expectedVersion"
} else {
    Write-Warning "aapt not found at $aapt. Package identity was not inspected."
}
Write-Host ("PASS APK size={0} bytes SHA-256={1}" -f $size, $hash)
Write-Host 'Preflight passed. Device steps remain pending until an authorized phone is connected.'
