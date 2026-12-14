$ErrorActionPreference = 'Stop'
$nombre = 'iotelito-check-' + [guid]::NewGuid().ToString('N').Substring(0, 10)
$anterior = $env:IOTELITO_TEST_MYSQL_URL
Push-Location (Split-Path $PSScriptRoot -Parent)
try {
    docker info --format '{{.ServerVersion}}'
    if ($LASTEXITCODE -ne 0) { throw 'Docker Desktop debe estar iniciado antes de ejecutar esta prueba.' }
    docker run --detach --rm --name $nombre --publish '127.0.0.1::3306' --env MYSQL_ALLOW_EMPTY_PASSWORD=yes --env MYSQL_DATABASE=iotelito_check mysql:8.4
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo iniciar MySQL desechable.' }
    $listo = $false
    for ($i = 0; $i -lt 60; $i++) {
        docker exec $nombre mysqladmin ping --silent 2>$null
        if ($LASTEXITCODE -eq 0) { $listo = $true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $listo) { throw 'MySQL no termino de iniciar.' }
    $puerto = (docker port $nombre 3306/tcp).Trim().Split(':')[-1]
    $env:IOTELITO_TEST_MYSQL_URL = "jdbc:mysql://127.0.0.1:$puerto/iotelito_check?allowPublicKeyRetrieval=true&useSSL=false"
    & .\mvnw.cmd '-Dtest=MysqlEsquemaTest' test
    if ($LASTEXITCODE -ne 0) { throw 'La comprobacion de esquema MySQL fallo.' }
} finally {
    docker rm --force $nombre 2>$null | Out-Null
    $env:IOTELITO_TEST_MYSQL_URL = $anterior
    Pop-Location
}
