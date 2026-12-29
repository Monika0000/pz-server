param([string]$ListDir = (Join-Path $PSScriptRoot '..\mods'), [switch]$DryRun)
$ErrorActionPreference = 'Stop'

$collections = @(
    @{ Id = '3865899251'; Title = "Monika's Server! | Server Mods"; File = 'server.txt' },
    @{ Id = '3865900491'; Title = "Monika's Server! | Client Mods (Viewpoint)"; File = 'client.txt' }
)
$body = @{ collectioncount = $collections.Count }
for ($i = 0; $i -lt $collections.Count; $i++) {
    $body["publishedfileids[$i]"] = $collections[$i].Id
}
$response = Invoke-RestMethod -Method Post -Body $body -TimeoutSec 30 `
    -Uri 'https://api.steampowered.com/ISteamRemoteStorage/GetCollectionDetails/v1/'

$jobs = @()
$removeCount = 0
foreach ($collection in $collections) {
    $details = $response.response.collectiondetails | Where-Object { $_.publishedfileid -eq $collection.Id }
    if ($details.result -ne 1) {
        throw "Steam did not return collection $($collection.Id)"
    }
    $current = @($details.children | ForEach-Object { $_.publishedfileid } | Where-Object { $_ })
    $wanted = @(Get-Content -LiteralPath (Join-Path $ListDir $collection.File) | ForEach-Object { $_.Trim() } | Where-Object { $_ })
    if ($wanted.Count -eq 0) {
        throw "$($collection.File) is empty"
    }
    $add = @($wanted | Where-Object { $current -notcontains $_ })
    $remove = @($current | Where-Object { $wanted -notcontains $_ })
    Write-Host "$($collection.Title): add $($add.Count), remove $($remove.Count)"
    $add | ForEach-Object { Write-Host "  + https://steamcommunity.com/sharedfiles/filedetails/?id=$_" }
    $remove | ForEach-Object { Write-Host "  - https://steamcommunity.com/sharedfiles/filedetails/?id=$_" }
    $removeCount += $remove.Count
    if ($add.Count + $remove.Count) {
        $jobs += [ordered]@{ collection = $collection.Id; title = $collection.Title; add = $add; remove = $remove }
    }
}

if ($jobs.Count -eq 0) {
    Write-Host 'Collections already match, nothing to do.'
    exit 0
}
$script = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $PSScriptRoot 'update-collections.js')
$script = $script.Replace('/*JOBS*/[]', (ConvertTo-Json -InputObject $jobs -Depth 4 -Compress))
if ($DryRun) {
    $script
    exit 0
}
if ($removeCount -and (Read-Host 'Mods marked with - will be removed from Steam. Continue? (y/n)') -ne 'y') {
    exit 1
}

$copied = $false
for ($attempt = 0; $attempt -lt 15 -and -not $copied; $attempt++) {
    try {
        Set-Clipboard -Value $script
        $copied = (Get-Clipboard -Raw) -eq $script
    } catch {
    }
    if (-not $copied) {
        Start-Sleep -Milliseconds 300
    }
}
if ($copied) {
    Write-Host 'Script copied. In Steam press F12, open Console, press Ctrl+V and Enter.'
} else {
    $file = Join-Path $env:TEMP 'pz-update-collections.js'
    Set-Content -LiteralPath $file -Value $script -Encoding UTF8
    Write-Host 'Clipboard is busy. In Notepad press Ctrl+A, Ctrl+C, then paste into the Steam console.'
    Start-Process notepad.exe -ArgumentList "`"$file`""
}
Start-Process "https://steamcommunity.com/sharedfiles/filedetails/?id=$($collections[0].Id)"
