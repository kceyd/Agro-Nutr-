# Backend NutriExpert: 3 microservicios simples

| Servicio | Puerto | Base de datos | Qué hace |
|---|---|---|---|
| `predios-service` | 8081 | `nutri_predios` | CRUD de predios + `POST /api/predios/sync` (lo usa la app) |
| `usuarios-service` | 8082 | `nutri_usuarios` | Registro, login y CRUD de usuarios (clave con BCrypt) |
| `mediciones-service` | 8083 | `nutri_mediciones` | Recibe y consulta mediciones + `POST /api/mediciones/sync` (lo usa la app) |

Cada servicio tiene **su propia base de datos y su propio usuario de MySQL** (ver `init.sql`) y no llama a los otros:
`mediciones-service` guarda `predioId` solo como número, no consulta a `predios-service`.

Stack (igual que tus otros proyectos): Java 21, Spring Boot 3.5, JPA/Hibernate, MySQL 8, Bean Validation,
Swagger (springdoc), DTOs Request/Response, `GlobalExceptionHandler`, `DataInitializer` con guarda `count() == 0`
y tres consultas por repositorio.

## Levantar todo con Docker
```bash
cd backend
docker compose up --build
```
Swagger: http://localhost:8081/swagger-ui.html · http://localhost:8082/swagger-ui.html · http://localhost:8083/swagger-ui.html

Prueba rápida (con los servicios corriendo): `bash probar.sh`

## Levantar sin Docker
1. `docker compose up mysql` (solo la base) o un MySQL propio con `init.sql` ejecutado.
2. En cada carpeta: `mvn spring-boot:run`

## Desplegar en AWS (EC2 + Docker)
Se usa `docker-compose.aws.yml`, que a diferencia del de desarrollo **no publica MySQL (3306)**, toma las
contraseñas de un `.env` generado con claves al azar, reinicia los contenedores solos y limita la memoria.

### 1. Crear la instancia (consola de AWS > EC2 > Launch instance)
| Opción | Valor |
|---|---|
| AMI | Ubuntu Server 24.04 LTS (también sirve Amazon Linux 2023) |
| Tipo | `t3.small` (2 GB). Con `t3.micro`/`t2.micro` (1 GB, capa gratuita) el script agrega 2 GB de swap, pero va lento |
| Key pair | Crea uno y guarda el `.pem` |
| Disco | 20 GB gp3 |
| Security group, entrada | SSH 22 **solo desde tu IP** · TCP 8081-8083 desde `0.0.0.0/0` · **no abras 3306** |

Después, en EC2 > Elastic IPs: **Allocate** y **Associate** a la instancia, para que la IP no cambie al reiniciarla
(esa IP queda dentro del APK).

### 2. Copiar el backend y ejecutar el script
Desde la raíz del proyecto, en tu PC (`ubuntu` en Ubuntu, `ec2-user` en Amazon Linux):
```bash
scp -i llave.pem -r backend ubuntu@<IP>:~/
ssh -i llave.pem ubuntu@<IP>
cd backend && sudo bash aws/instalar.sh
```
El script instala Docker, crea el `.env`, compila los 3 servicios uno por uno (la primera vez tarda unos 10 minutos)
y al final muestra la URL de Swagger. Para desplegar cambios de código, copia de nuevo `backend/` y vuelve a ejecutarlo:
conserva los datos y las claves.

### 3. Probar y conectar la app
```bash
bash probar.sh <IP>                # desde tu PC
```
En `local.properties` del proyecto Android: `backend.host=<IP>`, y vuelve a generar el APK.

### Seguridad y costo
- Los endpoints no piden autenticación: cualquiera con la IP puede leer o borrar datos. Úsalo para la demo y
  **detén la instancia después**. Si queda abierta, pon `DEMO_USUARIOS=false` en `.env` antes del primer arranque.
  Las cuentas demo que ya existan se borran con `DELETE /api/usuarios/{id}`.
- El tráfico va por http sin cifrar. Para https se necesita un dominio y un proxy con certificado (Nginx + Let's Encrypt o un ALB).
- Precio aproximado en us-east-1: `t3.small` ~0,02 USD/hora (~15 USD/mes encendida siempre), disco ~1,6 USD/mes y
  la Elastic IP ~0,005 USD/hora, **también con la instancia detenida**. Al terminar el ramo: Terminate y Release de la Elastic IP.

## Pruebas unitarias
JUnit 5 + Mockito (servicios) y `@WebMvcTest` + MockMvc (controladores). No necesitan MySQL ni Docker.
```bash
cd predios-service && mvn test     # igual en usuarios-service y mediciones-service
```
18 pruebas por servicio, 54 en total. El `Dockerfile` compila con `-DskipTests`, así que las pruebas se corren aparte.

## Conectar la app Android
La app ya usa los servicios (`backend.usar=true` por defecto). Solo hay que decirle dónde está el PC, en
`local.properties` de la raíz del proyecto Android:
- Emulador: nada que hacer (usa `10.0.2.2`).
- Teléfono por USB: `backend.host=localhost` y `adb reverse tcp:8081 tcp:8081` (lo mismo con 8082 y 8083).
- Teléfono en la misma Wi-Fi: `backend.host=<IP del PC>`.

Al compilar, `app/build.gradle.kts` pasa el host a `BuildConfig.BACKEND_HOST` y genera
`network_security_config.xml` permitiendo http solo hacia ese host. Detalle en el README principal.

## Datos de demostración (se cargan solo si la tabla está vacía)
- predios: los mismos 3 de la app (con `idLocal` 1, 2 y 3, para que al sincronizar no se dupliquen)
- usuarios: `agricultor@demo.cl` y `asesor@demo.cl`, clave `Demo1234` (**bórralas antes de usar de verdad**).
  En la app funcionan cuando el teléfono llega a `usuarios-service`; tras el primer ingreso quedan guardadas en el teléfono.
- mediciones: 2 de ejemplo del predio 1

## Limitaciones conocidas (a propósito, para mantenerlo simple)
- Sin JWT: el login devuelve los datos del usuario pero no un token. Los endpoints no exigen autenticación.
- Se usa http sin TLS (solo desarrollo). En producción: https y token.
- La app valida primero la cuenta guardada en el teléfono y solo consulta `usuarios-service` si no la tiene.
  Una cuenta creada sin red no se reenvía después al servidor.
- La sincronización identifica registros por `idLocal`; si dos teléfonos distintos usaran el mismo servidor, los ids de Room podrían chocar.
