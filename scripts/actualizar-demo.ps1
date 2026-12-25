# Actualiza la demo pública: descarga precios, exporta la cartera ficticia, compila el sitio y lo publica
# dentro del portfolio, en https://udamian.github.io/demos/cfinance/
#
#   .\scripts\actualizar-demo.ps1               # genera la demo y NO publica nada
#   .\scripts\actualizar-demo.ps1 -Publicar     # además la sube al portfolio
#
# Antes: backend en marcha (docker compose up -d), recolector instalado en collector\.venv y «npm ci» en frontend.
# Publicar solo cambia demos/cfinance/ y las páginas que el portfolio genera a partir de sus datos.
param(
    [switch]$Publicar,
    [string]$Portfolio = 'https://github.com/Udamian/Udamian.github.io.git',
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
    Write-Host 'No se ha publicado nada (usa -Publicar).'
    return
}

$corte = (Get-Content (Join-Path $sitio 'data/meta.json') -Raw | ConvertFrom-Json).cutOffDate
if ($corte -is [datetime]) { $corte = $corte.ToString('yyyy-MM-dd') }

# Copia limpia y temporal del portfolio: no toca la que puedas tener en el equipo.
$temporal = Join-Path ([IO.Path]::GetTempPath()) "cfinance-portfolio-$([guid]::NewGuid().ToString('N'))"
try {
    Ejecutar 'git' @('clone', '--quiet', '--depth', '1', '--config', 'core.autocrlf=false', $Portfolio, $temporal)

    # Guarda: solo se escribe en un repositorio que sea el portfolio y ya tenga la ficha de CFinance.
    $fichas = Join-Path $temporal 'data/projects.json'
    if (-not (Test-Path (Join-Path $temporal 'tools/build.py')) -or -not (Test-Path $fichas) -or
        @((Get-Content $fichas -Raw -Encoding UTF8 | ConvertFrom-Json).slug) -notcontains 'cfinance') {
        throw "$Portfolio no parece el portfolio (falta tools/build.py o la ficha «cfinance»). No se toca."
    }

    $destino = Join-Path $temporal 'demos/cfinance'
    if (Test-Path $destino) { Remove-Item $destino -Recurse -Force }
    New-Item -ItemType Directory -Path $destino -Force | Out-Null
    Get-ChildItem $sitio -Force | Copy-Item -Destination $destino -Recurse -Force

    Push-Location $temporal
    try {
        # Con la demo en su sitio, el generador del portfolio enseña el resultado de CFinance.
        Ejecutar $python @('-B', 'tools/build.py')
        Ejecutar 'git' @('add', '--all')
        $cambios = git status --porcelain
        if ($LASTEXITCODE -ne 0) { throw 'Ha fallado: git status' }
        if (-not $cambios) {
            Write-Host 'La demo publicada ya está al día: no hay nada que subir.'
            return
        }
        Ejecutar 'git' @('commit', '--quiet', '-m', "Demo de CFinance con datos a $corte")
        Ejecutar 'git' @('push', '--quiet', 'origin', 'HEAD:main')
    } finally { Pop-Location }
    Write-Host "Publicada la demo con datos a $corte. GitHub Pages tarda un par de minutos en mostrarla:"
    Write-Host 'https://udamian.github.io/demos/cfinance/'
} finally {
    if (Test-Path $temporal) { Remove-Item $temporal -Recurse -Force }
}
