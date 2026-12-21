# Compatible con Windows PowerShell 5.1 y PowerShell 7.
[CmdletBinding(SupportsShouldProcess)]
param(
    [ValidateSet('estado','siguiente','beta','rc','estable','patch','minor','major')]
    [string]$Accion = 'estado',
    [string]$Cambio,
    [string]$Requisitos,
    [switch]$ConservarMonitor
)
$ErrorActionPreference = 'Stop'
$archivo = Join-Path $PSScriptRoot 'version.properties'
$historial = Join-Path $PSScriptRoot 'CHANGELOG.md'
$original = [IO.File]::ReadAllText($archivo)
$datos = ConvertFrom-StringData $original
$version = $datos.versionName
$codigo = [int]$datos.versionCode
if ($version -cnotmatch '^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-(alpha|beta|rc)\.([1-9]\d*))?$') {
    throw 'Version no valida.'
}
$mayor, $menor, $parche = [int]$Matches[1], [int]$Matches[2], [int]$Matches[3]
$etapa = $Matches[4]
$numero = [int]$Matches[5]
if ($codigo -lt 1 -or $codigo -gt 2100000000 -or $datos.requisitosCommit -cnotmatch '^[a-f0-9]{40}$') {
    throw 'Revisa versionCode y requisitosCommit.'
}
Write-Output "KuskaGo v$version | Android $codigo | Requisitos $($datos.requisitosCommit)"
if ($Accion -eq 'estado') { return }
if ([string]::IsNullOrWhiteSpace($Cambio) -or $Cambio -match '[\r\n]') {
    throw 'Indica el resumen en una linea con -Cambio.'
}
$base = "$mayor.$menor.$parche"
switch ($Accion) {
    'siguiente' {
        if (!$etapa) { throw 'Para una version estable elige patch, minor o major.' }
        $nueva = "$base-$etapa.$($numero+1)"
    }
    'beta' {
        if ($etapa -ne 'alpha') { throw 'Solo se pasa a beta desde alpha.' }
        $nueva = "$base-beta.1"
    }
    'rc' {
        if ($etapa -ne 'beta') { throw 'Solo se pasa a rc desde beta.' }
        $nueva = "$base-rc.1"
    }
    'estable' {
        if ($etapa -ne 'rc') { throw 'Primero valida una version rc.' }
        $nueva = $base
    }
    default {
        if ($etapa) { throw 'Finaliza primero la version preliminar.' }
        if ($Accion -eq 'patch') { $nueva = "$mayor.$menor.$($parche+1)" }
        if ($Accion -eq 'minor') { $nueva = "$mayor.$($menor+1).0" }
        if ($Accion -eq 'major') { $nueva = "$($mayor+1).0.0" }
    }
}
if ($codigo -ge 2100000000) { throw 'Limite de versionCode alcanzado.' }
$codigo++
function Invoke-VersionGit([string]$Ruta, [string[]]$Parametros) {
    $resultado = & git -C $Ruta @Parametros
    if ($LASTEXITCODE -ne 0) { throw "No se pudo comprobar el repositorio $Ruta." }
    return $resultado
}
if ($ConservarMonitor) {
    if ($PSBoundParameters.ContainsKey('Requisitos')) { throw 'Elige -Requisitos o -ConservarMonitor.' }
    $revision = $datos.requisitosCommit
} else {
    if (!$Requisitos) { $Requisitos = Join-Path (Split-Path $PSScriptRoot -Parent) 'KuskaGo-Requisitos' }
    if (!(Test-Path (Join-Path $Requisitos 'scraper/nube.py'))) { throw 'Indica la ruta del monitor con -Requisitos.' }
    $revision = Invoke-VersionGit $Requisitos @('rev-parse','HEAD')
    if (Invoke-VersionGit $Requisitos @('status','--porcelain')) { throw 'Hay cambios sin confirmar en Requisitos.' }
}
if (Invoke-VersionGit $PSScriptRoot @('status','--porcelain','--','version.properties','CHANGELOG.md')) {
    throw 'Confirma los cambios de la version anterior antes de preparar otra.'
}
if (Invoke-VersionGit $PSScriptRoot @('tag','--list',"v$nueva")) { throw 'La etiqueta ya existe.' }
$texto = [IO.File]::ReadAllText($historial)
$pos = $texto.IndexOf("## $version ")
if ($pos -lt 0 -or $texto.Contains("## $nueva ")) { throw 'El historial no coincide con la version.' }
$fecha = Get-Date -Format 'yyyy-MM-dd'
$entrada = "## $nueva $([char]183) $fecha`n`nC$([char]243)digo Android $codigo $([char]183) Requisitos ``$revision```n`n- $($Cambio.Trim())`n`n"
$config = "versionName=$nueva`nversionCode=$codigo`nrequisitosCommit=$revision`n"
if ($PSCmdlet.ShouldProcess("KuskaGo v$nueva | Android $codigo | Requisitos $revision", 'Actualizar version.properties y CHANGELOG.md')) {
    $utf8 = New-Object System.Text.UTF8Encoding($false)
    try {
        [IO.File]::WriteAllText($archivo, $config, $utf8)
        [IO.File]::WriteAllText($historial, $texto.Insert($pos,$entrada), $utf8)
    } catch {
        [IO.File]::WriteAllText($archivo, $original, $utf8)
        throw
    }
    Write-Output "Preparada v$nueva con codigo $codigo. Revisa los cambios antes del commit."
}
