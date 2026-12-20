# Windows PowerShell 5.1 / PowerShell 7. Solo crea paquetes para pruebas alfa.
[CmdletBinding()]
param(
    [string]$Destino = 'C:\workspace\KuskaGo-Distribucion',
    [string]$Firma = 'C:\workspace\KuskaGo-FirmaAlfa',
    [switch]$Offline
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Security
$certificado = '71e3a5794056031ea72222766ba390d01af882849f7b085f9b0c53fb89cd87ca'
$almacen = Join-Path $Firma 'kuskago-alpha.p12'
$secreto = Join-Path $Firma 'alpha.dpapi'
$destinoBase = [IO.Path]::GetFullPath($Destino)
$inicio = Get-Location
$javaOriginal = $env:JAVA_HOME
$sdkOriginal = $env:ANDROID_HOME
$temporal = Join-Path ([IO.Path]::GetTempPath()) ("kuska-" + [guid]::NewGuid().ToString('N'))
try {
    Set-Location -LiteralPath $PSScriptRoot
    $commit = git rev-parse --verify HEAD
    if ($LASTEXITCODE) { throw 'No se pudo leer HEAD.' }
    $cambios = git status --porcelain -- app gradle gradlew.bat gradle.properties build.gradle.kts settings.gradle.kts version.properties
    if ($LASTEXITCODE -or $cambios) { throw 'Confirma antes los cambios de Android y version.properties.' }
    $config = ConvertFrom-StringData ([IO.File]::ReadAllText((Join-Path $PSScriptRoot 'version.properties')))
    $version = $config.versionName
    if ($version -cnotmatch '^\d+\.\d+\.\d+-alpha\.[1-9]\d*$') { throw 'La clave de pruebas solo admite versiones alfa.' }
    $tag = git tag --list "v$version"
    if ($LASTEXITCODE) { throw 'No se pudieron comprobar las etiquetas.' }
    if ($tag) {
        $etiquetado = git rev-list -1 "v$version"
        if ($LASTEXITCODE -or $etiquetado -ne $commit) { throw 'La etiqueta de esta version corresponde a otro commit. Prepara otra version.' }
    }
    $carpeta = Join-Path $destinoBase $version
    $nombre = "KuskaGo-$version.apk"
    $final = Join-Path $carpeta $nombre
    if (Test-Path -LiteralPath $final) { throw "Ya existe $final. No se sobrescribira." }
    if (!$env:JAVA_HOME) { $env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr" }
    if (!$env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:USERPROFILE\AppData\Local\Android\Sdk" }
    $java = Join-Path $env:JAVA_HOME 'bin\java.exe'
    $tools = Join-Path $env:ANDROID_HOME 'build-tools\36.0.0'
    $signer = Join-Path $tools 'lib\apksigner.jar'
    foreach ($ruta in @($java,$signer,"$tools\aapt.exe","$tools\zipalign.exe",$almacen,$secreto)) {
        if (!(Test-Path -LiteralPath $ruta -PathType Leaf)) { throw "Falta $ruta" }
    }

    # Compilar solo el commit. No copiar el local.properties del desarrollador.
    New-Item -ItemType Directory -Path $temporal | Out-Null
    git archive --format=zip -o "$temporal\src.zip" $commit
    if ($LASTEXITCODE) { throw 'Fallo git archive.' }
    Expand-Archive -LiteralPath "$temporal\src.zip" -DestinationPath "$temporal\src"
    Set-Location -LiteralPath "$temporal\src"
    if (Test-Path local.properties) { throw 'local.properties incluido en Git.' }
    $opciones = @('--no-daemon','--console=plain',':app:assembleRelease')
    if ($Offline) { $opciones += '--offline' }
    & .\gradlew.bat @opciones
    if ($LASTEXITCODE) { throw 'Fallo la compilacion Release.' }
    $cfg = @(Get-ChildItem app\build\generated -Recurse -Filter BuildConfig.java |
        Where-Object { $_.FullName -like '*\pe\kuskago\app\BuildConfig.java' })
    if ($cfg.Count -ne 1 -or !(Select-String -LiteralPath $cfg[0].FullName -Pattern 'GEMINI_API_KEY = "";' -Quiet)) {
        throw 'No se pudo confirmar que la clave de Gemini esta vacia.'
    }
    $paquetes = @(Get-ChildItem app\build\outputs\apk\release -Filter '*.apk')
    if ($paquetes.Count -ne 1) { throw 'Se esperaba un unico APK Release.' }
    $entrada = $paquetes[0].FullName
    & "$tools\zipalign.exe" -c 4 $entrada
    if ($LASTEXITCODE) { throw 'Alineacion incorrecta.' }
    $salida = Join-Path $temporal $nombre
    # La contrasena se entrega por la entrada estandar del firmador.
    $bytes = [Security.Cryptography.ProtectedData]::Unprotect(
        [IO.File]::ReadAllBytes($secreto), $null, [Security.Cryptography.DataProtectionScope]::CurrentUser)
    try {
        [Convert]::ToBase64String($bytes) | & $java -jar $signer sign --ks $almacen --ks-key-alias kuskago-alpha --ks-pass stdin --v4-signing-enabled false --out $salida $entrada
        if ($LASTEXITCODE) { throw 'Fallo la firma.' }
    } finally { [Array]::Clear($bytes,0,$bytes.Length) }

    $firmaApk = & $java -jar $signer verify --print-certs $salida
    if ($LASTEXITCODE -or !($firmaApk -match "^Signer #1 certificate SHA-256 digest: $certificado$")) {
        throw 'Firma distinta de la primera alfa.'
    }
    $info = & "$tools\aapt.exe" dump badging $salida
    $esperado = "package: name='pe.kuskago.app' versionCode='$($config.versionCode)' versionName='$version'"
    if ($LASTEXITCODE -or !$info[0].StartsWith($esperado) -or ($info -match '^application-debuggable')) {
        throw 'Paquete, version o modo de depuracion incorrecto.'
    }
    New-Item -ItemType Directory -Path $carpeta -Force | Out-Null
    [IO.File]::Copy($salida,$final,$false)
    Write-Output "APK firmado y verificado: $final"
    Write-Output "Commit: $commit"
    Write-Output "SHA-256: $((Get-FileHash -LiteralPath $final).Hash)"
} finally {
    Set-Location -LiteralPath $inicio.Path
    $env:JAVA_HOME = $javaOriginal
    $env:ANDROID_HOME = $sdkOriginal
    if (Test-Path -LiteralPath $temporal) {
        $rutaTemporal = (Resolve-Path -LiteralPath $temporal).Path
        if ($rutaTemporal -eq $temporal -and (Split-Path $rutaTemporal -Leaf) -match '^kuska-[a-f0-9]{32}$') {
            Remove-Item -LiteralPath $rutaTemporal -Recurse -Force
        }
    }
}
