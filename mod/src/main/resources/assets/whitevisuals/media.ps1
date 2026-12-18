# WhiteVisuals Musik-Helfer (nur Windows): liest die laufende Wiedergabe aus den Windows-Mediensteuerungen
# (Spotify, Browser, Apple Music, …) und schreibt bei jeder Änderung eine JSON-Zeile:
# {"title","artist","app","playing","cover"}; cover = Base64-PNG 64x64 mit runden Ecken, nur bei neuem Titel.
# Liest nur, steuert nichts und sendet nichts ins Netz. Endet mit dem Spiel (Prozess-ID als erstes Argument).
param([int] $parent = 0)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]

$asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
} | Select-Object -First 1

function Await($operation, [Type] $type) {
    $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
    if (-not $task.Wait(3000)) { return $null }
    $task.Result
}

function Cover($properties) {
    if ($null -eq $properties.Thumbnail) { return '' }
    $stream = Await ($properties.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
    if ($null -eq $stream) { return '' }
    $source = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
    $image = [System.Drawing.Image]::FromStream($source)
    try {
        # quadratisch aus der Mitte, 64x64, runde Ecken
        $side = [Math]::Min($image.Width, $image.Height)
        $crop = New-Object System.Drawing.Rectangle ([int](($image.Width - $side) / 2)), ([int](($image.Height - $side) / 2)), $side, $side
        $bitmap = New-Object System.Drawing.Bitmap 64, 64
        $g = [System.Drawing.Graphics]::FromImage($bitmap)
        $g.SmoothingMode = 'AntiAlias'
        $g.InterpolationMode = 'HighQualityBicubic'
        $path = New-Object System.Drawing.Drawing2D.GraphicsPath
        $r = 22
        $path.AddArc(0, 0, $r, $r, 180, 90); $path.AddArc(64 - $r, 0, $r, $r, 270, 90)
        $path.AddArc(64 - $r, 64 - $r, $r, $r, 0, 90); $path.AddArc(0, 64 - $r, $r, $r, 90, 90)
        $path.CloseFigure()
        $g.SetClip($path)
        $g.DrawImage($image, (New-Object System.Drawing.Rectangle 0, 0, 64, 64), $crop, 'Pixel')
        $g.Dispose()
        $out = New-Object System.IO.MemoryStream
        $bitmap.Save($out, [System.Drawing.Imaging.ImageFormat]::Png)
        $bitmap.Dispose()
        [Convert]::ToBase64String($out.ToArray())
    } finally {
        $image.Dispose()
        $source.Dispose()
    }
}

$manager = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$last = ''
$lastTrack = ''
while ($true) {
    if ($parent -and -not (Get-Process -Id $parent -ErrorAction SilentlyContinue)) { exit }
    $cover = ""
    $line = '{"title":"","artist":"","app":"","playing":false,"cover":""}'
    try {
        $session = $manager.GetCurrentSession()
        foreach ($candidate in $manager.GetSessions()) {
            if ($candidate.GetPlaybackInfo().PlaybackStatus -ne 'Playing') { continue }
            if ($candidate.SourceAppUserModelId -match 'Spotify') { $session = $candidate; break }
            if ($null -eq $session -or $session.GetPlaybackInfo().PlaybackStatus -ne 'Playing') { $session = $candidate }
        }
        if ($null -ne $session) {
            $props = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            if ($null -ne $props -and $props.Title) {
                $playing = $session.GetPlaybackInfo().PlaybackStatus -eq 'Playing'
                $track = "$($props.Title)|$($props.Artist)"
                $cover = ''
                if ($track -ne $lastTrack) { try { $cover = Cover $props } catch { $cover = '' } }
                $line = [ordered]@{ title = [string]$props.Title; artist = [string]$props.Artist; app = [string]$session.SourceAppUserModelId; playing = $playing; cover = $cover; track = $track } | ConvertTo-Json -Compress
                if ($cover) { $lastTrack = $track }
            }
        }
    } catch {
        # Wiedergabe gerade nicht lesbar: als „nichts läuft“ melden
    }
    if ($null -eq $session) { $lastTrack = "" }
    $key = $line -replace '"cover":"[^"]*",?', ''
    if ($key -ne $last -or $cover) {
        $last = $key
        [Console]::Out.WriteLine($line)
        [Console]::Out.Flush()
    }
    Start-Sleep -Milliseconds 900
}
