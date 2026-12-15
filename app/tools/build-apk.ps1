# Compila l'APK di prova e lo salva come "Flutter - v.X.Y.Z.apk"
# nella cartella build\app\outputs\flutter-apk.
#
# A ogni esecuzione la versione sale (in pubspec.yaml):
#   .\tools\build-apk.ps1                 0.0.1 -> 0.0.2  (correzioni e piccole novità)
#   .\tools\build-apk.ps1 -Parte minor    0.0.2 -> 0.1.0  (funzionalità nuove)
#   .\tools\build-apk.ps1 -Parte major    0.1.0 -> 1.0.0  (versione importante)
#   .\tools\build-apk.ps1 -Ip 192.168.1.20  indirizzo del PC in Wi-Fi (vedi ipconfig)
param(
    [ValidateSet('patch', 'minor', 'major')]
    [string]$Parte = 'patch',
    [string]$Ip = '192.168.15.66'
)
$ErrorActionPreference = 'Stop'

$app = Split-Path $PSScriptRoot -Parent
$pubspec = Join-Path $app 'pubspec.yaml'
$flutter = 'C:\Users\utente\develop\flutter\bin\flutter.bat'
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'

# 1. Legge "version: 0.0.1+1" (nome della versione + numero progressivo)
$testo = [IO.File]::ReadAllText($pubspec)
if ($testo -notmatch '(?m)^version: (\d+)\.(\d+)\.(\d+)\+(\d+)\s*$') {
    throw "Riga 'version: X.Y.Z+N' non trovata in pubspec.yaml"
}
$major = [int]$Matches[1]; $minor = [int]$Matches[2]; $patch = [int]$Matches[3]; $build = [int]$Matches[4]
$vecchia = "$major.$minor.$patch"

# 2. Calcola la nuova versione
switch ($Parte) {
    'major' { $major++; $minor = 0; $patch = 0 }
    'minor' { $minor++; $patch = 0 }
    'patch' { $patch++ }
}
$build++
$versione = "$major.$minor.$patch"
Write-Host "Versione: $vecchia -> $versione (build $build)"

$nuovo = [regex]::Replace($testo, '(?m)^version: .*$', "version: $versione+$build")
[IO.File]::WriteAllText($pubspec, $nuovo)

# 3. Compila con gli indirizzi dei server sul PC
Push-Location $app
try {
    & $flutter build apk --debug `
        "--dart-define=AUTH_URL=http://${Ip}:8081" `
        "--dart-define=BACKEND_URL=http://${Ip}:8082"
    if ($LASTEXITCODE -ne 0) { throw "Compilazione non riuscita" }
}
catch {
    [IO.File]::WriteAllText($pubspec, $testo)   # la versione torna com'era
    throw
}
finally {
    Pop-Location
}

# 4. Rinomina come "Flutter - v.X.Y.Z.apk"
$cartella = Join-Path $app 'build\app\outputs\flutter-apk'
$destinazione = Join-Path $cartella "Flutter - v.$versione.apk"
Move-Item (Join-Path $cartella 'app-debug.apk') $destinazione -Force
Remove-Item (Join-Path $cartella 'app-debug.apk.sha1') -ErrorAction SilentlyContinue
Write-Host "Pronto: $destinazione"
