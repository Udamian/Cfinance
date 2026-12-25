# Actualiza la demo pública: descarga precios, exporta la cartera ficticia, compila el sitio y lo publica.
#
#   .\scripts\actualizar-demo.ps1                                   # genera la demo y NO publica nada
#   .\scripts\actualizar-demo.ps1 -Publicar https://github.com/USUARIO/cfinance-demo.git
#
# Antes: backend en marcha (docker compose up -d), recolector instalado en collector\.venv y «npm ci» en frontend.
# El repositorio de la demo es aparte del código: cada publicación sustituye su contenido entero.
param(
    [string]$Publicar,
    [switch]$SinDescargar
)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot -Parent

# PowerShell no se detiene solo cuando falla un programa externo.
function Ejecutar([string]$Programa, [string[]]$Argumentos) {
    & $Programa @Argumentos
    if ($LASTEXITCODE -ne 0) { throw "Ha fallado: $Programa $($Argumentos -join ' ')" }
}

$python = Join-Path $raiz 'collector\.venv\Scripts\python.exe'
if (-not (Test-Path $python)) { $python = Join-Path $raiz 'collector/.venv/bin/python' }
if (-not (Test-Path $python)) { throw 'No encuentro collector\.venv. Instala el recolector (ver README).' }

if (-not $SinDescargar) {
    Ejecutar $python @('-m', 'cfinance_collector.collect', '--all')
}
Ejecutar $python @('-m', 'cfinance_collector.demo')

Push-Location (Join-Path $raiz 'frontend')
try { Ejecutar 'npm' @('run', 'build:demo') } finally { Pop-Location }
$sitio = Join-Path $raiz 'frontend/dist-demo'

if (-not $Publicar) {
    Write-Host ''
    Write-Host 'Demo generada en frontend\dist-demo. Para verla: cd frontend; npm run preview:demo'
    Write-Host 'No se ha publicado nada (usa -Publicar <repositorio de la demo>).'
    return
}

# Guarda: se va a sustituir el contenido del destino, así que solo vale un repositorio vacío o que ya sea la demo.
$temporal = Join-Path ([IO.Path]::GetTempPath()) "cfinance-demo-$([guid]::NewGuid().ToString('N'))"
try {
    Ejecutar 'git' @('clone', '--quiet', '--depth', '1', $Publicar, $temporal)
    $contenido = @(Get-ChildItem $temporal -Force | Where-Object { $_.Name -notin '.git', 'README.md', 'LICENSE' })
    if ($contenido.Count -gt 0 -and -not (Test-Path (Join-Path $temporal 'data/meta.json'))) {
        throw "$Publicar tiene otros contenidos y no parece el repositorio de la demo. No se toca."
    }

    # Un solo commit sin historia: los datos de un mes no se quedan guardados al publicar el siguiente.
    Remove-Item (Join-Path $temporal '.git') -Recurse -Force
    Get-ChildItem $temporal -Force | Where-Object { $_.Name -notin 'README.md', 'LICENSE' } | Remove-Item -Recurse -Force
    Get-ChildItem $sitio -Force | Copy-Item -Destination $temporal -Recurse -Force

    $corte = (Get-Content (Join-Path $sitio 'data/meta.json') -Raw | ConvertFrom-Json).cutOffDate
    if ($corte -is [datetime]) { $corte = $corte.ToString('yyyy-MM-dd') }
    Push-Location $temporal
    try {
        Ejecutar 'git' @('init', '--quiet')
        Ejecutar 'git' @('add', '--all')
        Ejecutar 'git' @('commit', '--quiet', '-m', "Demo con datos a $corte")
        Ejecutar 'git' @('push', '--quiet', '--force', $Publicar, 'HEAD:refs/heads/main')
    } finally { Pop-Location }
    Write-Host "Publicada la demo con datos a $corte."
} finally {
    if (Test-Path $temporal) { Remove-Item $temporal -Recurse -Force }
}
