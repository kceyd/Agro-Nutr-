#!/bin/bash
# Lo ejecuta MySQL una sola vez, la primera vez que arranca con el volumen vacío
# (docker-entrypoint-initdb.d). Hace lo mismo que ../init.sql, pero con las contraseñas de .env.
# Sin "set -u": si el archivo no es ejecutable, el entrypoint de MySQL lo carga con "source"
# y esa opción quedaría activa también para el resto del entrypoint.

mysql --protocol=socket -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS nutri_predios    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS nutri_usuarios   CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS nutri_mediciones CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'nutri_predios'@'%'    IDENTIFIED BY '${PREDIOS_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'nutri_usuarios'@'%'   IDENTIFIED BY '${USUARIOS_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'nutri_mediciones'@'%' IDENTIFIED BY '${MEDICIONES_DB_PASSWORD}';

-- Cada usuario solo ve su propia base.
GRANT ALL PRIVILEGES ON nutri_predios.*    TO 'nutri_predios'@'%';
GRANT ALL PRIVILEGES ON nutri_usuarios.*   TO 'nutri_usuarios'@'%';
GRANT ALL PRIVILEGES ON nutri_mediciones.* TO 'nutri_mediciones'@'%';
FLUSH PRIVILEGES;
SQL
