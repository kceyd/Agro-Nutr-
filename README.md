# NutriExpert (AgroNutri) - Registro y Estimación Nutricional Agrícola en Terreno (DSY1105)

App Android (Kotlin + Jetpack Compose + Material 3, MVVM) con backend de microservicios Spring Boot, del caso de Consultora Gestión y Proyectos Limitada.

## Integrantes
Equipo08 - Desarrollo de Aplicaciones Móviles (DSY1105)

| Integrante | Rol / aportes principales |
|---|---|
| Aaron Nicodemo Barrios Jimenez | PENDIENTE: completar por el equipo (por ejemplo: app móvil, microservicios, pruebas) |
| Diego Alejandro Torres Magne | PENDIENTE: completar por el equipo |
| Sergio Eduardo Pizarro Berrios | PENDIENTE: completar por el equipo |

Planificación en Trello: [tablero del equipo](https://trello.com/b/UyGvy54V/mi-tablero-de-trello). Forma de trabajo en `CONTRIBUTING.md`.

## Cómo abrirlo
1. Android Studio > File > Open > la carpeta raíz del proyecto (la que contiene `settings.gradle.kts`).
2. Esperar el Gradle Sync (necesita internet la primera vez).
3. Ejecutar en emulador o teléfono Android 8.0+ (API 26).

## Funcionalidades
- Registro e inicio de sesión por perfil (Agricultor / Asesor agrónomo). La cuenta se guarda en el teléfono
  (Room, clave con PBKDF2 + salt) y además se registra en `usuarios-service`.
- Predios y registro de mediciones (pH, CE, N, P, K, Ca, Mg) con validación de rangos y foto foliar
  tomada con la cámara nativa (miniatura con `TakePicturePreview`, sin permisos extra).
- Estimación básica de fertirriego (requerimientos de referencia en `domain/Fertirriego.kt`), total kg/ha,
  compartir la recomendación y validación de la medición por el asesor.
- Historial con buscador.
- Clima del predio con la API externa Open-Meteo (Retrofit propio): condición actual, pronóstico de 3 días y aviso para el fertirriego.
- Offline-first con Room/SQLite: todo se guarda primero en el teléfono y se sincroniza con los microservicios
  apenas hay red (ver [Conexión con los microservicios](#conexión-con-los-microservicios)).
- Animaciones (entrada escalonada, contadores, barras de nutrientes, indicador de red) y diseño adaptable
  (grillas de 1 a 3 columnas y riel lateral en pantallas anchas).
- Pruebas unitarias en la app y en los 3 microservicios, y APK release firmado desde Gradle.

Detalle de las mejoras de la v2 en `docs/MEJORAS_NUTRIEXPERT.md`.

## Validación centralizada
Todas las reglas (predios, mediciones, correo, contraseña) viven en `domain/Validacion.kt` y se prueban en
`ValidacionTest`/`FertirriegoTest`. Los ViewModels llaman a esas reglas y exponen el error de cada campo; las
pantallas solo lo dibujan con el componente `CampoValidado` (`ui/components`), así todos los formularios
muestran el error igual (borde rojo, ícono de advertencia y mensaje bajo el campo). Los microservicios
aplican los mismos rangos con Bean Validation.

## Conexión con los microservicios
La app usa el backend por defecto (`USAR_BACKEND_REAL = true`). Ambos valores salen de `local.properties`
(se leen en `app/build.gradle.kts` y llegan al código por `BuildConfig`), así que no hay que tocar código:

```properties
# local.properties (no se sube al repositorio)
backend.host=10.0.2.2   # IP del PC donde corre Docker. 10.0.2.2 es el valor por defecto (PC visto desde el emulador)
backend.usar=true       # false = no llama al backend y simula la sincronización
```

| Dónde corre la app | `backend.host` |
|---|---|
| Emulador de Android Studio | `10.0.2.2` (no hace falta escribirlo) |
| Teléfono por USB | `localhost`, y en el PC: `adb reverse tcp:8081 tcp:8081`, `adb reverse tcp:8082 tcp:8082` y `adb reverse tcp:8083 tcp:8083` |
| Teléfono en la misma Wi-Fi | La IP del PC, por ejemplo `192.168.1.50` |
| Backend en AWS EC2 | La Elastic IP de la instancia (funciona con cualquier red, incluso datos móviles) |

`network_security_config.xml` se genera al compilar con ese host: http sin TLS se permite solo hacia `backend.host`
(y `10.0.2.2`/`localhost`); el resto del tráfico, como Open-Meteo, sigue exigiendo https.
Después de cambiar `local.properties` hay que volver a compilar.

Qué usa la app de cada servicio:

| Acción en la app | Servicio | Qué pasa si no hay red o el PC está apagado |
|---|---|---|
| Crear predio / medición, validar medición | `POST /api/predios/sync` y `POST /api/mediciones/sync` | Queda pendiente (contador en la barra superior) y se envía sola al volver la red |
| Crear cuenta | `POST /api/usuarios/registro` | La cuenta funciona igual en el teléfono; esa copia no llega al servidor |
| Iniciar sesión | Primero la cuenta local; si no existe en el teléfono, `POST /api/usuarios/login` | Solo funcionan las cuentas ya guardadas en el teléfono |

Cuando `usuarios-service` acepta un login, la app guarda una copia local de la cuenta para que la próxima vez
funcione sin conexión.

### Cuentas de demostración
`agricultor@demo.cl` (perfil Agricultor) y `asesor@demo.cl` (perfil Asesor agrónomo), clave `Demo1234`.
Las crea `usuarios-service` al arrancar, así que **sirven en la app solo si los microservicios están corriendo y
el teléfono llega al PC** la primera vez. Después de ese primer ingreso quedan guardadas en el teléfono.
Sin backend, crea una cuenta nueva desde "Registrarse".

## Endpoints utilizados

### Microservicios propios (Spring Boot)
Cada servicio tiene su propia base MySQL y Swagger en `/swagger-ui.html`. Más detalle en `backend/README.md`.

| Servicio (puerto) | Método y ruta | Descripción |
|---|---|---|
| predios (8081) | `GET /api/predios?nombre=` | Lista y busca predios |
| predios (8081) | `GET /api/predios/{id}` | Obtiene un predio |
| predios (8081) | `GET /api/predios/resumen` | Total de predios y superficie |
| predios (8081) | `POST /api/predios` | Crea un predio |
| predios (8081) | `PUT /api/predios/{id}` | Edita un predio |
| predios (8081) | `DELETE /api/predios/{id}` | Elimina un predio |
| predios (8081) | `POST /api/predios/sync` | Sincroniza predios desde la app (**usado por la app**) |
| usuarios (8082) | `POST /api/usuarios/registro` | Registra un usuario (**usado por la app**) |
| usuarios (8082) | `POST /api/usuarios/login` | Inicia sesión (**usado por la app**) |
| usuarios (8082) | `GET /api/usuarios?rol=` | Lista usuarios |
| usuarios (8082) | `GET /api/usuarios/{id}` | Obtiene un usuario |
| usuarios (8082) | `PUT /api/usuarios/{id}` | Edita un usuario |
| usuarios (8082) | `DELETE /api/usuarios/{id}` | Elimina un usuario |
| mediciones (8083) | `GET /api/mediciones?predioId=` | Lista mediciones |
| mediciones (8083) | `GET /api/mediciones/{id}` | Obtiene una medición |
| mediciones (8083) | `GET /api/mediciones/resumen` | Resumen por cultivo y estado |
| mediciones (8083) | `POST /api/mediciones` | Crea una medición |
| mediciones (8083) | `POST /api/mediciones/sync` | Sincroniza mediciones desde la app (**usado por la app**) |
| mediciones (8083) | `PATCH /api/mediciones/{id}/validar` | Valida una medición |
| mediciones (8083) | `DELETE /api/mediciones/{id}` | Elimina una medición |

### API externa (Retrofit propio)
| Dato | Valor |
|---|---|
| API | [Open-Meteo](https://open-meteo.com) – pronóstico del tiempo, gratuita y sin API key |
| URL base | `https://api.open-meteo.com/` (HTTPS) |
| Endpoint | `GET /v1/forecast?latitude=&longitude=&current=temperature_2m,relative_humidity_2m,precipitation,weather_code,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_sum,et0_fao_evapotranspiration&timezone=America/Santiago&forecast_days=3` |
| Código | `data/remote/ClimaApi.kt` (DTOs, interfaz `OpenMeteoApi`, `ClimaRetrofit` con su propio `Retrofit.Builder`), `data/ClimaRepository.kt`, `domain/Clima.kt`, `ui/viewmodel/ClimaViewModel.kt` |
| Pantallas | Tarjeta **"Clima del predio"** (`ui/components/TarjetaClima.kt`) en **Registro de medición** y en **Recomendación** |
| Qué muestra | Temperatura, condición, humedad, viento y lluvia actuales; máx./mín., lluvia y ET0 de 3 días; aviso si se espera lluvia (≥ 5 mm en 48 h) o demanda de agua alta (ET0 ≥ 5 mm/día) |
| Ubicación | Latitud/longitud del predio (columnas Room v4, opcionales en "Nuevo predio"); sin coordenadas se usa Quillota como referencia |
| Sin red | La tarjeta lo indica y consulta sola al volver la conexión; el registro de mediciones sigue funcionando offline |

## Pasos para ejecutar

### 1. Microservicios (requiere Docker Desktop)
```bash
cd backend
docker compose up --build
```
- Levanta MySQL 8 (crea las 3 bases con `init.sql`) y los servicios en los puertos 8081, 8082 y 8083.
- Swagger: http://localhost:8081/swagger-ui.html, http://localhost:8082/swagger-ui.html y http://localhost:8083/swagger-ui.html
- Prueba rápida: `bash probar.sh`
- Apagar: `docker compose down` (con `-v` borra los datos).

Para dejarlos en un servidor en la nube: **AWS EC2** con `docker-compose.aws.yml` y `sudo bash aws/instalar.sh`.
Los pasos están en [`backend/README.md`](backend/README.md#desplegar-en-aws-ec2--docker). Luego `backend.host=<IP de la instancia>`.

### Despliegue usado en la entrega (AWS Academy Learner Lab)
| Dato | Valor |
|---|---|
| Instancia | EC2 Ubuntu 24.04, t3.small, región us-east-1 (`i-02185208a073ee0df`) |
| IP | Elastic IP `3.218.243.34` (no cambia al detener la instancia) |
| Servicios | `http://3.218.243.34:8081` predios · `:8082` usuarios · `:8083` mediciones (Swagger en `/swagger-ui.html` de cada uno) |
| Instalación | `backend/` copiado con `scp` y `sudo bash aws/instalar.sh` (Docker, `.env` con claves al azar, MySQL sin puerto público) |
| App | El APK de `app/release/` se compiló con `backend.host=3.218.243.34`, así que sincroniza con este servidor desde cualquier red |

El Learner Lab apaga la instancia al terminar cada sesión: antes de usar la app hay que entrar al laboratorio y presionar
**Start Lab**; los contenedores arrancan solos. Para comprobar que responde: `bash backend/probar.sh 3.218.243.34`.

Swagger de cada microservicio en AWS (abrir con `http://`, no `https://`):
- predios: http://3.218.243.34:8081/swagger-ui.html
- usuarios: http://3.218.243.34:8082/swagger-ui.html
- mediciones: http://3.218.243.34:8083/swagger-ui.html

En cada uno: abrir un endpoint → **Try it out** → **Execute**. Por ejemplo, `GET /api/mediciones` muestra las mediciones
que la app sincronizó desde el celular.
Al terminar, **End Lab**: los endpoints no piden autenticación y están abiertos a internet mientras la instancia está encendida.

### 2. App
1. Abrir el proyecto en Android Studio y esperar el Gradle Sync.
2. Si usas un teléfono, configura `backend.host` en `local.properties` (tabla de [Conexión con los microservicios](#conexión-con-los-microservicios)).
3. Ejecutar en emulador o teléfono Android 8.0+ (API 26).

## Pruebas unitarias

### App (JUnit 4)
`app/src/test`: 20 pruebas en 5 clases: `ValidacionTest` (5) y `FiltroNumericoTest` (2) en `ValidacionTest.kt`,
`FertirriegoTest` (3), y `ClimaTest` (7) y `CoordenadasTest` (3) en `ClimaTest.kt`.
```bash
./gradlew testReleaseUnitTest
```

### Microservicios (JUnit 5 + Mockito + MockMvc)
No necesitan MySQL ni Docker: el repositorio se reemplaza por un mock.

| Servicio | Clase de prueba | Qué prueba | Pruebas |
|---|---|---|---|
| predios | `PredioServiceTest` | Listar y buscar, crear con nombre recortado, 404, sincronizar sin duplicar por `idLocal`, rechazo del lote completo si un predio es inválido, resumen | 10 |
| predios | `PredioControllerTest` | Códigos 200/201/204/400/404 y errores por campo | 8 |
| usuarios | `UsuarioServiceTest` | Registro con correo normalizado y clave BCrypt, correo duplicado, login correcto, clave/perfil incorrectos, usuario desactivado, mismo mensaje si el correo no existe | 10 |
| usuarios | `UsuarioControllerTest` | 201 sin exponer la clave, 400 con clave débil o correo inválido, 409, 200/401 en login | 8 |
| mediciones | `MedicionServiceTest` | Copia de campos, orden por fecha, upsert por `idLocal` (validación reenviada), rechazo por pH fuera de rango, validar, resumen por cultivo | 10 |
| mediciones | `MedicionControllerTest` | 200/201/204/400/404, rango de pH, id no numérico | 8 |

```bash
cd backend/predios-service && mvn test      # igual en usuarios-service y mediciones-service
```
Resultado: 54 pruebas, 0 fallas (18 por servicio).

Si `mvn` no se reconoce, falta instalar Maven: descargar Maven 3.9.x desde https://maven.apache.org/download.cgi,
descomprimirlo, agregar su carpeta `bin` al `Path` y definir `JAVA_HOME` (sirve el Java de Android Studio,
`C:\Program Files\Android\Android Studio\jbr`). Después hay que abrir una terminal nueva, o reiniciar Android Studio
si se usa su terminal. La primera ejecución descarga las librerías y tarda unos minutos.

En Android Studio también se pueden correr las pruebas de la app: clic derecho en la carpeta `cl.duoc.agronutri (test)`
→ **Run 'Tests in cl.duoc.agronutri'**.

## APK release firmado
El APK se firma desde Gradle con la llave del repositorio:

1. La llave (keystore PKCS12) está en `jks/firma` y sus datos en `keystore.properties`:
   ```properties
   storeFile=jks/firma
   storePassword=<clave del almacén>
   keyAlias=key0
   keyPassword=<clave de la llave>
   ```
2. En `app/build.gradle.kts`, `signingConfigs { create("release") { ... } }` lee esos valores y el build `release` usa `signingConfig = signingConfigs.getByName("release")`.
3. Generar el APK (Gradle 8.9 necesita JDK 17 o 21; el JDK 25 que trae Android Studio no sirve para la línea de comandos):
   ```bash
   ./gradlew assembleRelease
   ```
   Queda en `app/build/outputs/apk/release/app-release.apk`; la copia entregada está en `app/release/app-release.apk`.

Nota: la llave y sus claves están en el repositorio solo porque es un trabajo académico y lo pide la pauta; no se debe reutilizar para publicar una app real.

### Evidencia de la firma
Salida de `apksigner verify --print-certs app/release/app-release.apk` y `keytool -list -keystore jks/firma`:

| Dato | Valor |
|---|---|
| APK | `app/release/app-release.apk` · `cl.duoc.agronutri` 1.0 (versionCode 1) · minSdk 26 · targetSdk 35 · 9,7 MB |
| Esquema de firma | APK Signature Scheme v2 (verificado) |
| Certificado | `CN=SERGIO, OU=cl, O=duoc, L=valparaiso, ST=viña del mar, C=chile` |
| SHA-256 del certificado en el APK | `0d:e2:64:56:d9:54:ec:ea:e4:a8:03:86:6b:3c:c2:a5:bd:92:c0:f4:c5:b1:41:c1:00:2c:3c:fe:e3:01:96:5a` |
| Llave `jks/firma` | PKCS12, 1 entrada: `key0` (PrivateKeyEntry, creada el 21-11-2026), misma huella SHA-256 |

Como la huella del certificado del APK es la misma que la de `jks/firma`, el APK está firmado con la llave del repositorio.
Para verificarlo uno mismo:
```bash
apksigner verify --print-certs app/release/app-release.apk
keytool -list -keystore jks/firma
```

## Trabajo en equipo
Ver `CONTRIBUTING.md` (ramas por tarea, issues, Pull Requests con revisión cruzada). La planificación de tareas está en el [tablero de Trello](https://trello.com/b/UyGvy54V/mi-tablero-de-trello) y los commits de cada integrante, en el historial de GitHub.

## Estructura
`data/` (Room, Retrofit, repositorio) · `domain/` (reglas) · `ui/` (pantallas, ViewModels, tema) · `backend/` (microservicios) · `jks/` (llave de firma) · `docs/`

## Documentación
- `backend/README.md`: microservicios (puertos, bases de datos, cómo levantarlos, datos demo y limitaciones).
- `docs/MEJORAS_NUTRIEXPERT.md`: mejoras de la v2 y la API externa de clima (v2.1).
- `CONTRIBUTING.md`: forma de trabajo del equipo.
- `docs/Guia_Presentacion_NutriExpert.pdf`: guía de la presentación del EFT (qué graba y qué explica cada integrante).
