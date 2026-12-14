param([string]$BaseUrl = 'https://bkmx72ue4k.execute-api.us-east-1.amazonaws.com')
$ErrorActionPreference = 'Stop'
if (-not $BaseUrl.StartsWith('https://')) { throw 'Usa HTTPS para no exponer los tokens.' }
function Comprobar([string]$Ruta, [int]$Esperado, [string]$Token = '', [string]$Metodo = 'GET', [string]$Cuerpo = '') {
    $headers = @{}
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    $argsPeticion = @{ Uri = "$($BaseUrl.TrimEnd('/'))/api/v1$Ruta"; Method = $Metodo; Headers = $headers }
    if ($Cuerpo) { $argsPeticion.Body = $Cuerpo; $argsPeticion.ContentType = 'application/json' }
    $respuesta = Invoke-WebRequest @argsPeticion -SkipHttpErrorCheck
    if ([int]$respuesta.StatusCode -ne $Esperado) { throw "$Metodo $Ruta devolvio $($respuesta.StatusCode), se esperaba $Esperado" }
    $json = $respuesta.Content | ConvertFrom-Json
    if ($Esperado -ge 400 -and (-not $json.codigo -or -not $json.mensaje)) { throw "Error sin codigo/mensaje: $Ruta" }
    Write-Host "APROBADO $Metodo $Ruta HTTP $Esperado"
    return $json
}
$salud = Comprobar '/health' 200
if ($salud.ok -ne $true) { throw 'Health no devuelve ok:true' }
$catalogo = Comprobar '/aeropuertos' 200
if (-not $catalogo.aeropuertos -or -not $catalogo.aeropuertos[0].ciudadesHotel) { throw 'Catalogo incompleto' }
$null = Comprobar '/taxistas/me' 401
$null = Comprobar '/taxistas/me' 401 'invalido'
if ($env:TAXI_CLIENT_TOKEN -and $env:TAXI_DRIVER_TOKEN) {
    # Comprobar primero que ambos tokens son validos evita confundir un 401 con un control de rol.
    $null = Comprobar '/taxistas/me' 200 $env:TAXI_DRIVER_TOKEN
    $null = Comprobar '/taxistas/me' 403 $env:TAXI_CLIENT_TOKEN
    $null = Comprobar '/servicios' 403 $env:TAXI_DRIVER_TOKEN 'POST' '{"reservaId":1,"aeropuertoCodigo":"LIM","hora":"14:30","pasajeros":1,"maletas":0}'
} else {
    Write-Host 'PENDIENTE roles reales: configurar TAXI_CLIENT_TOKEN y TAXI_DRIVER_TOKEN sin guardarlos en archivos.'
}
