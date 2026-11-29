<?php
declare(strict_types=1);

mysqli_report(MYSQLI_REPORT_ERROR | MYSQLI_REPORT_STRICT);

$url = getenv('DB_URL') ?: '';
if (!preg_match('~^jdbc:mariadb://([^:/?]+)(?::([0-9]+))?/([^?]+)~', $url, $parts)) {
    fwrite(STDERR, "DB_URL no es una direccion MariaDB valida.\n");
    exit(1);
}

$role = getenv('TARGET_ADMIN_ROLE') ?: 'ADMIN';
$email = strtolower(trim(getenv('TARGET_ADMIN_EMAIL') ?: getenv('LIBRARY_ADMIN_EMAIL') ?: ''));
$password = getenv('NEW_ADMIN_PASSWORD') ?: '';
if (!in_array($role, ['ADMIN', 'SUPERADMIN'], true) || $email === '' || strlen($password) < ($role === 'SUPERADMIN' ? 16 : 12) || strlen($password) > 72) {
    fwrite(STDERR, "Indica una cuenta privilegiada y una clave de 12 a 72 bytes (16 minimo para superadministracion).\n");
    exit(1);
}

try {
    $db = new mysqli($parts[1], getenv('DB_USER'), getenv('DB_PASSWORD'), $parts[3], (int) ($parts[2] ?: 3306));
    $db->set_charset('utf8mb4');
    $db->begin_transaction();
    $check = $db->prepare("SELECT id FROM usuarios WHERE email = ? AND rol = ? AND activo = TRUE FOR UPDATE");
    $check->bind_param('ss', $email, $role);
    $check->execute();
    $check->store_result();
    if ($check->num_rows !== 1) {
        throw new RuntimeException('No se encontro una cuenta administradora activa con ese correo.');
    }
    $check->bind_result($id);$check->fetch();$check->close();

    $hash = password_hash($password, PASSWORD_BCRYPT);
    $update = $db->prepare("UPDATE usuarios SET password_hash = ?,version_seguridad=version_seguridad+1 WHERE id=?");
    $update->bind_param('si', $hash, $id);
    $update->execute();
    if ($update->affected_rows !== 1) {
        throw new RuntimeException('No se pudo actualizar la cuenta administradora.');
    }
    $sessions = $db->prepare('DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME=?');
    $sessions->bind_param('s', $email);$sessions->execute();
    $audit = $db->prepare("INSERT INTO auditoria(usuario_id,accion,entidad,entidad_id,fecha,detalle) VALUES(?,'CAMBIAR_CLAVE_ADMIN','USUARIO',?,CURRENT_TIMESTAMP,'Restablecimiento mediante herramienta local; sesiones revocadas')");
    $audit->bind_param('ii', $id, $id);$audit->execute();
    $db->commit();
    echo "Clave actualizada en MariaDB y sesiones anteriores revocadas.\n";
} catch (Throwable $error) {
    if (isset($db)) $db->rollback();
    fwrite(STDERR, $error->getMessage() . "\n");
    exit(1);
}
