param([switch]$Check, [switch]$NoOpen, [string]$Steam, [string]$UserDir = (Join-Path $env:USERPROFILE 'Zomboid'))
$ErrorActionPreference = 'Stop'
$collections = @('3865899251', '3865900491')

function Stop-Install([string]$Message) {
    Write-Host $Message -ForegroundColor Red
    exit 1
}

if (-not $Steam) {
    $Steam = (Get-ItemProperty 'HKCU:\Software\Valve\Steam' -ErrorAction SilentlyContinue).SteamPath
}
$folders = if ($Steam) { Join-Path $Steam 'steamapps\libraryfolders.vdf' }
if (-not $folders -or -not (Test-Path -LiteralPath $folders)) {
    Stop-Install 'Steam не найден / Steam not found'
}
$library = Select-String -LiteralPath $folders -Pattern '"path"\s+"(.+?)"' |
    ForEach-Object { $_.Matches[0].Groups[1].Value.Replace('\\', '\') } |
    Where-Object { Test-Path -LiteralPath (Join-Path $_ 'steamapps\appmanifest_108600.acf') } |
    Select-Object -First 1
if (-not $library) {
    Stop-Install 'Project Zomboid не найден / not found'
}
$game = Join-Path $library 'steamapps\common\ProjectZomboid'
$content = Join-Path $library 'steamapps\workshop\content\108600'

$body = @{ collectioncount = $collections.Count }
for ($i = 0; $i -lt $collections.Count; $i++) {
    $body["publishedfileids[$i]"] = $collections[$i]
}
$response = Invoke-RestMethod -Method Post -Body $body -TimeoutSec 30 `
    -Uri 'https://api.steampowered.com/ISteamRemoteStorage/GetCollectionDetails/v1/'
$ids = @($response.response.collectiondetails | ForEach-Object { $_.children } |
    ForEach-Object { $_.publishedfileid } | Where-Object { $_ } | Sort-Object -Unique)
if ($ids.Count -eq 0) {
    Stop-Install 'Steam не вернул состав коллекций / Steam returned no collection items'
}

function Get-Missing($Items) {
    , @($Items | Where-Object { -not (Test-Path -LiteralPath (Join-Path $content "$_\mods")) })
}

$missing = Get-Missing $ids
Write-Host "Игра / game: $game"
Write-Host "Моды / mods: $($ids.Count - $missing.Count) / $($ids.Count)"
$launcher = Join-Path $game 'ProjectZomboid64.json'
$text = [IO.File]::ReadAllText($launcher)
$hasAgent = $text.Contains('zbNative')
Write-Host "ZombieBuddy: $(if ($hasAgent) { 'установлен / installed' } else { 'не установлен / not installed' })"
if ($Check) {
    exit 0
}
if (Get-Process ProjectZomboid64 -ErrorAction SilentlyContinue) {
    Stop-Install 'Закройте игру и запустите скрипт снова / Close the game and run this again'
}

foreach ($collection in $response.response.collectiondetails) {
    $missing = Get-Missing $collection.children.publishedfileid
    if (-not $missing.Count) {
        continue
    }
    Write-Host 'В Steam откроется коллекция. Нажмите «Подписаться на всё», дальше установщик продолжит сам.'
    Write-Host "A Steam collection will open. Click 'Subscribe to all', the installer will continue by itself."
    Write-Host "https://steamcommunity.com/sharedfiles/filedetails/?id=$($collection.publishedfileid)"
    if (-not $NoOpen) {
        Start-Process "steam://url/CommunityFilePage/$($collection.publishedfileid)"
    }
    while ($missing.Count) {
        Write-Host "`rОсталось скачать / left to download: $($missing.Count)   " -NoNewline
        Start-Sleep -Seconds 3
        $missing = Get-Missing $missing
    }
    Write-Host ''
}

$libs = Join-Path $content '3619862853\mods\ZombieBuddy\libs'
foreach ($name in 'ZombieBuddy.jar', 'zbNative.dll') {
    Copy-Item -LiteralPath (Join-Path $libs $name) -Destination $game -Force
}
if (-not $hasAgent) {
    $changed = ([regex]'("vmArgs"\s*:\s*\[)').Replace($text, '$1 "-agentlib:zbNative",', 1)
    if ($changed -eq $text) {
        Stop-Install "Неизвестный формат / unknown format: $launcher"
    }
    $changed | ConvertFrom-Json | Out-Null
    Copy-Item -LiteralPath $launcher -Destination "$launcher.bak" -Force
    [IO.File]::WriteAllText($launcher, $changed)
}

Add-Type -AssemblyName System.Drawing
$patches = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $PSScriptRoot '..\patches\patches.json') | ConvertFrom-Json
foreach ($patch in $patches | Where-Object { $_.type -eq 'png_8bit' -and $ids -contains $_.mod }) {
    $count = 0
    foreach ($file in Get-ChildItem -Path (Join-Path $content "$($patch.mod)\$($patch.files)") -ErrorAction SilentlyContinue) {
        $bytes = [IO.File]::ReadAllBytes($file.FullName)
        # Байт 24 заголовка PNG хранит глубину, байт 25 - тип цвета; палитру (3) игра читает при любой глубине.
        if ($bytes[24] -eq 8 -or $bytes[25] -eq 3) {
            continue
        }
        $image = New-Object Drawing.Bitmap (New-Object IO.MemoryStream (, $bytes))
        $area = New-Object Drawing.Rectangle 0, 0, $image.Width, $image.Height
        $copy = $image.Clone($area, [Drawing.Imaging.PixelFormat]::Format32bppArgb)
        $copy.Save($file.FullName, [Drawing.Imaging.ImageFormat]::Png)
        $copy.Dispose()
        $image.Dispose()
        $count++
    }
    Write-Host "Патч / patch: $($patch.name), $count"
}

$preset = "Monika's Server"
$mods = @(Get-Content -Encoding UTF8 -LiteralPath (Join-Path $PSScriptRoot '..\mods\mod-ids.txt') | ForEach-Object { $_.Trim() } | Where-Object { $_ })
$active = Join-Path $UserDir 'mods\default.txt'
$presets = Join-Path $UserDir 'Lua\pz_modlist_settings.cfg'
New-Item -ItemType Directory -Force -Path (Split-Path $active), (Split-Path $presets) | Out-Null

$old = @()
if (Test-Path -LiteralPath $active) {
    $old = @([regex]::Matches([IO.File]::ReadAllText($active), '(?m)^\s*mod\s*=\s*(.+?),?\s*$') | ForEach-Object { $_.Groups[1].Value })
}
$changed = ($old -join ';') -cne ($mods -join ';')
$lines = if (Test-Path -LiteralPath $presets) { [IO.File]::ReadAllLines($presets) } else { '!fav!:' }
$lines = @($lines | Where-Object { $_ -and -not $_.StartsWith("${preset}:") })
if ($old.Count -and $changed) {
    $lines += "Backup $(Get-Date -Format 'yyyy-MM-dd HH-mm-ss'):" + ($old -join ';') + ';'
}
$lines += "${preset}:" + ($mods -join ';') + ';'
[IO.File]::WriteAllText($presets, ($lines -join "`n") + "`n")
if ($changed) {
    $rows = @('VERSION = 1,', '', 'mods', '{') + @($mods | ForEach-Object { "    mod = $_," }) + @('}', '', 'maps', '{', '}', '')
    [IO.File]::WriteAllText($active, $rows -join "`r`n")
}
Write-Host "Набор модов выбран / mod preset selected: $preset ($($mods.Count))"

Write-Host 'Готово. После обновления игры или модов запустите скрипт ещё раз.' -ForegroundColor Green
Write-Host 'Done. Run this again after a game or mod update.' -ForegroundColor Green
