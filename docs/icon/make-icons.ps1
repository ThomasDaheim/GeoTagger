# Creates the GeoTagger icons from GeoTagger.svg (plan 13):
#   src/main/resources/icon/GeoTagger-<n>.png for n = 16, 24, 32, 48, 64, 128, 256 and src/main/resources/icon/GeoTagger.ico
# Edge (headless) renders the SVG in 256 px with a transparent background, System.Drawing scales it down, the ICO holds
# the PNGs as they are (PNG entries, Windows Vista and later).
# Run from anywhere: powershell -ExecutionPolicy Bypass -File docs\icon\make-icons.ps1
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$svg = Join-Path $PSScriptRoot 'GeoTagger.svg'
$target = Join-Path $PSScriptRoot '..\..\src\main\resources\icon' | Resolve-Path -ErrorAction SilentlyContinue
if (-not $target) {
    $target = New-Item -ItemType Directory -Force (Join-Path $PSScriptRoot '..\..\src\main\resources\icon')
}
$target = "$target"
$edge = @("${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe", "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe") |
        Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $edge) {
    throw 'Microsoft Edge not found'
}

$work = Join-Path ([IO.Path]::GetTempPath()) ('geotagger-icon-' + [Guid]::NewGuid())
New-Item -ItemType Directory $work | Out-Null
try {
    $big = Join-Path $work 'GeoTagger-256.png'
    $uri = ([Uri]$svg).AbsoluteUri
    $process = Start-Process -FilePath $edge -Wait -PassThru -WindowStyle Hidden -ArgumentList @(
        '--headless=new', '--disable-gpu', '--hide-scrollbars', "--user-data-dir=$work\profile",
        '--default-background-color=00000000', '--window-size=256,256', "--screenshot=$big", $uri)
    if (-not (Test-Path $big)) {
        throw "Edge didn't write the screenshot (exit code $($process.ExitCode))"
    }

    $source = [System.Drawing.Image]::FromFile($big)
    $pngs = @()
    try {
        foreach ($size in 16, 24, 32, 48, 64, 128, 256) {
            $file = Join-Path $target "GeoTagger-$size.png"
            $bitmap = New-Object System.Drawing.Bitmap $size, $size, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
            $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
            $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
            $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
            $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
            $graphics.DrawImage($source, 0, 0, $size, $size)
            $graphics.Dispose()
            $bitmap.Save($file, [System.Drawing.Imaging.ImageFormat]::Png)
            $bitmap.Dispose()
            $pngs += , @($size, [IO.File]::ReadAllBytes($file))
        }
    } finally {
        $source.Dispose()
    }

    # ICO: header, one 16 byte entry per image, then the PNG data
    $stream = New-Object IO.MemoryStream
    $writer = New-Object IO.BinaryWriter $stream
    $writer.Write([UInt16]0)
    $writer.Write([UInt16]1)
    $writer.Write([UInt16]$pngs.Count)
    $offset = 6 + 16 * $pngs.Count
    foreach ($png in $pngs) {
        $size = $png[0]
        $writer.Write([Byte]($size % 256))
        $writer.Write([Byte]($size % 256))
        $writer.Write([Byte]0)
        $writer.Write([Byte]0)
        $writer.Write([UInt16]1)
        $writer.Write([UInt16]32)
        $writer.Write([UInt32]$png[1].Length)
        $writer.Write([UInt32]$offset)
        $offset += $png[1].Length
    }
    foreach ($png in $pngs) {
        $writer.Write([byte[]]$png[1])
    }
    $writer.Flush()
    [IO.File]::WriteAllBytes((Join-Path $target 'GeoTagger.ico'), $stream.ToArray())
    $writer.Dispose()
} finally {
    Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
Get-ChildItem $target | Select-Object Name, Length
