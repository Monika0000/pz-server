$file = Join-Path $PSScriptRoot 'fill-collections.js'
$text = Get-Content -Raw -Encoding UTF8 -LiteralPath $file
for ($attempt = 0; $attempt -lt 15; $attempt++) {
    try {
        Set-Clipboard -Value $text -ErrorAction Stop
        if ((Get-Clipboard -Raw) -eq $text) {
            Write-Host 'Script copied. In Steam press F12, open Console, press Ctrl+V and Enter.'
            exit 0
        }
    } catch {
    }
    Start-Sleep -Milliseconds 300
}
Write-Host 'Clipboard is busy. In Notepad press Ctrl+A, Ctrl+C, then paste into the Steam console.'
if ($args -notcontains '-NoNotepad') {
    Start-Process notepad.exe -ArgumentList "`"$file`""
}
exit 1
