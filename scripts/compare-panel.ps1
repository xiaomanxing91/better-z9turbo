<#
.SYNOPSIS
Compares two 1260x2800 control center screenshots on Windows.

.DESCRIPTION
The PNG shows Before on the left and After on the right, both at 25%.
The report counts exact ARGB changes at original size in fixed panel regions.
Pixel differences are informational; existing output files are never replaced.

.EXAMPLE
./scripts/compare-panel.ps1 -Before build/before.png -After build/after.png -Output build/panel-compare.png
#>

#Requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Before,
    [Parameter(Mandatory)][string]$After,
    [Parameter(Mandatory)][string]$Output
)

$ErrorActionPreference = 'Stop'
if (-not $IsWindows) { throw 'This script requires Windows System.Drawing.' }
Add-Type -AssemblyName System.Drawing

$beforeFile = Get-Item -LiteralPath $Before
$afterFile = Get-Item -LiteralPath $After
if ($beforeFile -isnot [IO.FileInfo] -or $afterFile -isnot [IO.FileInfo]) {
    throw 'Both input paths must be files.'
}
$outputPath = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Output)
if ($outputPath -eq $beforeFile.FullName -or $outputPath -eq $afterFile.FullName) {
    throw 'The output must not overwrite an input image.'
}
if ([IO.Path]::GetExtension($outputPath) -ne '.png') { throw 'The output must be a .png file.' }
if (Test-Path -LiteralPath $outputPath) { throw "The output path already exists: $outputPath" }

function Read-Pixels([System.Drawing.Bitmap]$Bitmap, [System.Drawing.Rectangle]$Rect) {
    $pixels = [int[]]::new($Rect.Width * $Rect.Height)
    $data = $Bitmap.LockBits($Rect, [System.Drawing.Imaging.ImageLockMode]::ReadOnly,
        [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    try {
        for ($y = 0; $y -lt $Rect.Height; $y++) {
            $row = [IntPtr]::Add($data.Scan0, $y * $data.Stride)
            [Runtime.InteropServices.Marshal]::Copy($row, $pixels, $y * $Rect.Width, $Rect.Width)
        }
    } finally {
        $Bitmap.UnlockBits($data)
    }
    return ,$pixels
}

$left = $right = $preview = $graphics = $stream = $null
try {
    $left = [System.Drawing.Bitmap]::new($beforeFile.FullName)
    $right = [System.Drawing.Bitmap]::new($afterFile.FullName)
    foreach ($inputImage in @(
        @{ File = $beforeFile; Image = $left }
        @{ File = $afterFile; Image = $right }
    )) {
        $image = $inputImage.Image
        if ($image.Width -ne 1260 -or $image.Height -ne 2800) {
            throw ('Expected 1260x2800, got {0}x{1}: {2}' -f $image.Width, $image.Height, $inputImage.File.FullName)
        }
    }

    # Original pixels: header including top buttons, main cards, and right page rail.
    # The system gesture bar and wallpaper margins are outside these rectangles.
    $regions = [ordered]@{
        Status     = [System.Drawing.Rectangle]::FromLTRB(0, 0, 1260, 430)
        Controls   = [System.Drawing.Rectangle]::FromLTRB(100, 430, 1144, 2700)
        Navigation = [System.Drawing.Rectangle]::FromLTRB(1144, 1050, 1260, 1650)
    }
    $report = foreach ($region in $regions.GetEnumerator()) {
        $a = Read-Pixels $left $region.Value
        $b = Read-Pixels $right $region.Value
        $changed = 0
        for ($i = 0; $i -lt $a.Length; $i++) {
            if ($a[$i] -ne $b[$i]) { $changed++ }
        }
        [pscustomobject]@{
            Region         = $region.Key
            ChangedPixels  = $changed
            TotalPixels    = $a.Length
            ChangedPercent = [Math]::Round(100.0 * $changed / $a.Length, 5)
        }
    }

    $preview = [System.Drawing.Bitmap]::new(642, 700)
    $graphics = [System.Drawing.Graphics]::FromImage($preview)
    $graphics.Clear([System.Drawing.Color]::FromArgb(34, 34, 34))
    $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $graphics.DrawImage($left, [System.Drawing.Rectangle]::new(0, 0, 315, 700))
    $graphics.DrawImage($right, [System.Drawing.Rectangle]::new(327, 0, 315, 700))

    # CreateNew also refuses existing hard links and path aliases at open time.
    $stream = [IO.File]::Open($outputPath, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write)
    $preview.Save($stream, [System.Drawing.Imaging.ImageFormat]::Png)
    Write-Host "Preview (Before | After): $outputPath"
    $report
} finally {
    foreach ($resource in @($stream, $graphics, $preview, $right, $left)) {
        if ($null -ne $resource) { $resource.Dispose() }
    }
}
