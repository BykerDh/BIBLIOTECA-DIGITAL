param([ValidateSet('ADMIN','SUPERADMIN')][string]$Rol='ADMIN')
$ErrorActionPreference = 'Stop'
$Rol = $Rol.ToUpperInvariant()
$projectRoot = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$envFile = Join-Path $projectRoot '.local.env.ps1'
$phpFile = Join-Path $PSScriptRoot 'cambiar-clave-admin.php'
$phpExe = 'C:\xampp\php\php.exe'

if (-not (Test-Path -LiteralPath $envFile)) { throw 'No existe .local.env.ps1. Inicia la aplicacion una vez primero.' }
if (-not (Test-Path -LiteralPath $phpExe)) { throw 'No se encontro PHP de XAMPP.' }
. $envFile
$passwordVariable = if ($Rol -eq 'SUPERADMIN') { 'LIBRARY_SUPERADMIN_PASSWORD' } else { 'LIBRARY_ADMIN_PASSWORD' }
$accountEmail = if ($Rol -eq 'SUPERADMIN') { $env:LIBRARY_SUPERADMIN_EMAIL } else { $env:LIBRARY_ADMIN_EMAIL }
$minimum = if ($Rol -eq 'SUPERADMIN') { 16 } else { 12 }
$current = Get-Content -LiteralPath $envFile -Raw
$pattern = '(?m)^\$env:' + $passwordVariable + '\s*=.*$'
if ([string]::IsNullOrWhiteSpace($accountEmail) -or -not [regex]::IsMatch($current,$pattern)) {
    throw 'Faltan las credenciales de ese rol en .local.env.ps1. Ejecuta primero run-local.ps1.'
}

$newSecure = Read-Host "Nueva clave de $Rol (minimo $minimum caracteres)" -AsSecureString
$confirmSecure = Read-Host 'Repite la nueva clave' -AsSecureString
$newPassword = [System.Net.NetworkCredential]::new('', $newSecure).Password
$confirmation = [System.Net.NetworkCredential]::new('', $confirmSecure).Password
if ($newPassword -cne $confirmation) { throw 'Las claves no coinciden.' }
if ($newPassword.Length -lt $minimum -or [System.Text.Encoding]::UTF8.GetByteCount($newPassword) -gt 72) {
    throw "La clave debe tener al menos $minimum caracteres y no superar 72 bytes."
}

$env:NEW_ADMIN_PASSWORD = $newPassword
$env:TARGET_ADMIN_EMAIL = $accountEmail
$env:TARGET_ADMIN_ROLE = $Rol
try {
    & $phpExe $phpFile
    if ($LASTEXITCODE -ne 0) { throw 'No se actualizo la clave en MariaDB.' }

    $line = '$env:' + $passwordVariable + '=' + "'" + $newPassword.Replace("'", "''") + "'"
    $updated = [regex]::Replace($current, $pattern, [System.Text.RegularExpressions.MatchEvaluator]{ param($match) $line })
    [System.IO.File]::WriteAllText($envFile, $updated, [System.Text.UTF8Encoding]::new($false))
    Write-Output 'Listo. Se cerraron las sesiones anteriores. Ingresa con la nueva clave.'
} finally {
    Remove-Item Env:NEW_ADMIN_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:TARGET_ADMIN_EMAIL -ErrorAction SilentlyContinue
    Remove-Item Env:TARGET_ADMIN_ROLE -ErrorAction SilentlyContinue
    $newPassword = $null
    $confirmation = $null
}
