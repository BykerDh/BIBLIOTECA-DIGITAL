$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location -LiteralPath $projectRoot

& 'C:\xampp\php\php.exe' 'scripts\setup-xampp.php'
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar la configuracion local de XAMPP.' }

. '.\.local.env.ps1'
$env:SPRING_THYMELEAF_CACHE = 'false'
& '.\mvnw.cmd' 'spring-boot:run'
