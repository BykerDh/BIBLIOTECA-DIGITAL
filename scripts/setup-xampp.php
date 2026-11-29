<?php
declare(strict_types=1);

$localFile = dirname(__DIR__) . DIRECTORY_SEPARATOR . '.local.env.ps1';
// Completa instalaciones nuevas o anteriores sin sobrescribir sus credenciales.
function conSuperadministrador(string $content): string {
    $email = preg_match('/^\$env:LIBRARY_SUPERADMIN_EMAIL\s*=/m', $content) === 1;
    $password = preg_match('/^\$env:LIBRARY_SUPERADMIN_PASSWORD\s*=/m', $content) === 1;
    if ($email !== $password) {
        throw new RuntimeException('La configuracion del superadministrador esta incompleta. Revisa ambos valores en .local.env.ps1.');
    }
    if ($email) return $content;
    return $content . "\r\n\$env:LIBRARY_SUPERADMIN_EMAIL='superadmin@biblioteca.local'\r\n"
        . "\$env:LIBRARY_SUPERADMIN_PASSWORD='" . bin2hex(random_bytes(16)) . "'\r\n";
}
if (is_file($localFile)) {
    $current = file_get_contents($localFile);
    if ($current === false) throw new RuntimeException('No se pudo leer la configuracion local.');
    $updated = conSuperadministrador($current);
    if ($updated !== $current && file_put_contents($localFile, $updated, LOCK_EX) === false)
        throw new RuntimeException('No se pudo completar la configuracion del superadministrador.');
    echo "Configuracion local lista. Se conservaron las credenciales existentes.\n";
    exit(0);
}

$configFile = 'C:/xampp/phpMyAdmin/config.inc.php';
if (!is_file($configFile)) {
    fwrite(STDERR, "No se encontro la configuracion de phpMyAdmin de XAMPP.\n");
    exit(1);
}

$cfg = [];
require $configFile;
$server = $cfg['Servers'][1];
$admin = new mysqli($server['host'], $server['user'], $server['password']);
$admin->set_charset('utf8mb4');

$database = 'biblioteca_digital';
$user = 'biblioteca_proyecto_app';
$exists = $admin->query("SELECT User FROM mysql.user WHERE User = 'biblioteca_proyecto_app' AND Host = '127.0.0.1'");
if ($exists->num_rows > 0) {
    fwrite(STDERR, "Ya existe la cuenta de base de datos. Configurala manualmente antes de continuar.\n");
    exit(1);
}

$dbPassword = bin2hex(random_bytes(24));
$adminPassword = bin2hex(random_bytes(16));
$admin->query("CREATE DATABASE IF NOT EXISTS `$database` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
$admin->query("CREATE USER '$user'@'127.0.0.1' IDENTIFIED BY '$dbPassword'");
$admin->query("GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES ON `$database`.* TO '$user'@'127.0.0.1'");

$content = "\$env:DB_URL='jdbc:mariadb://127.0.0.1:3306/biblioteca_digital'\r\n"
    . "\$env:DB_USER='$user'\r\n"
    . "\$env:DB_PASSWORD='$dbPassword'\r\n"
    . "\$env:LIBRARY_ADMIN_EMAIL='admin@biblioteca.local'\r\n"
    . "\$env:LIBRARY_ADMIN_PASSWORD='$adminPassword'\r\n";
if (file_put_contents($localFile, conSuperadministrador($content), LOCK_EX) === false) {
    fwrite(STDERR, "Cuenta creada, pero no se pudo guardar la configuracion local.\n");
    exit(1);
}
echo "Base de datos y cuenta de aplicacion creadas. Configuracion guardada en .local.env.ps1.\n";
