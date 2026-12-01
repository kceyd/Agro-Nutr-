# NutriExpert (AgroNutri)

Registro y estimación nutricional agrícola en terreno · Asignatura DSY1105 (Desarrollo de Aplicaciones Móviles)

App Android (Kotlin, Jetpack Compose, Material 3, MVVM) con un backend de 3 microservicios Spring Boot, desarrollada para el caso de Consultora Gestión y Proyectos Limitada.

## Integrantes

Equipo08

| Integrante | Rol / aportes principales |
|---|---|
| Aaron Nicodemo Barrios Jimenez | Desarrollo de la app Android: pantallas en Compose, base local Room/SQLite, modo offline y sincronización. Apoyo en pruebas y documentación |
| Diego Alejandro Torres Magne | Desarrollo del backend: microservicios Spring Boot, bases MySQL, Docker y Swagger. Apoyo en la conexión de la app con los servicios |
| Sergio Eduardo Pizarro Berrios | Calidad e integración: validaciones, pruebas unitarias, API externa de clima, firma del APK y documentación. Apoyo en la app y el backend |

Planificación en Trello: COMPLETAR enlace del tablero. Flujo de trabajo del equipo en `CONTRIBUTING.md`.

## Contenido

1. [Qué hace la app](#qué-hace-la-app)
2. [Arquitectura y conexiones](#arquitectura-y-conexiones)
3. [Tecnologías](#tecnologías)
4. [Estructura del repositorio](#estructura-del-repositorio)
5. [Cómo ejecutar el backend](#cómo-ejecutar-el-backend)
6. [Cómo ejecutar la app](#cómo-ejecutar-la-app)
7. [Cuentas de demostración](#cuentas-de-demostración)
8. [Endpoints](#endpoints)
9. [API externa: Open-Meteo](#api-externa-open-meteo)
10. [APK firmado](#apk-firmado)
11. [Pruebas](#pruebas)
12. [Limitaciones conocidas](#limitaciones-conocidas)
13. [Documentación adicional](#documentación-adicional)

## Qué hace la app

- **Login por perfil:** Agricultor o Asesor agrónomo. Registro de cuentas con validación de correo y contraseña (8 o más caracteres, una mayúscula y un número).
- **Predios:** lista de predios y alta con nombre, superficie (0 a 1000 ha) y coordenadas opcionales.
- **Registro de mediciones:** cultivo, etapa, pH, CE, N, P, K, Ca y Mg, con validación de rangos y foto foliar (cámara nativa y FileProvider).
- **Recomendación de fertirriego:** compara lo medido con el requerimiento del cultivo y la etapa, y calcula los kg/ha de cada fertilizante (requerimientos ficticios en `domain/Fertirriego.kt`). Se puede compartir y el asesor puede **validar** la medición.
- **Clima del predio:** tarjeta con la API externa Open-Meteo (condición actual y pronóstico de 3 días) con aviso para el fertirriego.
- **Historial** con buscador, catálogo de fertilizantes (SQLite) y bitácora de eventos (SQLiteOpenHelper).
- **Offline-first:** todo se guarda primero en Room/SQLite. Un indicador muestra el estado de la red y los registros pendientes; cuando hay red y pendientes, la app sincroniza sola con los microservicios.
- **Interfaz:** animaciones (entrada escalonada de tarjetas, contadores, barras de nutrientes), grillas de 1 a 3 columnas y riel lateral en pantallas anchas.

## Arquitectura y conexiones

```
App Android (Room/SQLite, offline)
   |  Retrofit (http://10.0.2.2:PUERTO en emulador)
   |-- POST /api/predios/sync      -> predios-service    :8081 -> BD nutri_predios
   |-- POST /api/mediciones/sync   -> mediciones-service :8083 -> BD nutri_mediciones
   |-- POST /api/usuarios/registro -> usuarios-service   :8082 -> BD nutri_usuarios
   |
   '-- GET api.open-meteo.com (clima) -> API externa, directo, no pasa por los microservicios
```

- Room es la fuente de verdad de la app. La sincronización con los microservicios se hace aparte, cuando hay red (primero predios, luego mediciones).
- Cada microservicio tiene **su propia base de datos y su propio usuario de MySQL** (un solo servidor MySQL con 3 bases, ver `backend/init.sql`).
- Los microservicios **no se llaman entre sí**: `mediciones.predioId` es solo un número (el `idLocal` del predio).
- La sincronización identifica los registros por `idLocal` (el id de Room), por eso es idempotente: reenviar no duplica y, si el asesor valida una medición, el registro se actualiza.
- El login es local en la app. Al registrar una cuenta, se envía además una copia a `usuarios-service` (clave con BCrypt).

Archivos clave de la conexión:

| Archivo | Función |
|---|---|
| `app/.../data/remote/ApiService.kt` | Dirección y puertos, interfaces Retrofit y DTOs |
| `app/.../data/AgroRepository.kt` | `sincronizarPendientes()` y la bandera `USAR_BACKEND_REAL` |
| `app/.../ui/viewmodel/MainViewModel.kt` | Dispara la sincronización automática |
| `app/.../ui/viewmodel/UsuarioViewModel.kt` | Envía el registro de cuenta a usuarios-service |
| `app/src/main/res/xml/network_security_config.xml` | Permite http solo hacia `10.0.2.2` y `localhost` |
| `backend/docker-compose.yml` | MySQL y los 3 servicios |

## Tecnologías

**App:** Kotlin, Jetpack Compose, Material 3, MVVM, Room (versión 4 de la base), SQLite, Retrofit con Gson, coroutines y Flow. minSdk 26 (Android 8.0), compileSdk y targetSdk 35.

**Backend:** Java 21, Spring Boot 3.5.0, Spring Data JPA/Hibernate, MySQL 8.0, Bean Validation, Swagger (springdoc 2.8.6), DTOs Request/Response, `GlobalExceptionHandler` y Docker.

## Estructura del repositorio

```
NutriExpert/
├── app/                     App Android
│   └── src/main/java/cl/duoc/agronutri/
│       ├── data/            Room, SQLite, Retrofit y repositorios
│       ├── domain/          Reglas (Validacion, Fertirriego, Clima)
│       └── ui/              Pantallas, ViewModels y tema
├── backend/
│   ├── predios-service/     Puerto 8081
│   ├── usuarios-service/    Puerto 8082
│   ├── mediciones-service/  Puerto 8083
│   ├── docker-compose.yml
│   ├── init.sql             Crea las 3 bases y sus usuarios
│   └── probar.sh            Prueba rápida de los servicios
├── jks/                     Llave de firma
├── docs/                    Documentación de mejoras
├── keystore.properties      Datos de la llave de firma
└── README.md
```

## Cómo ejecutar el backend

Requisito: Docker Desktop.

```bash
cd backend
docker compose up --build
```

- Levanta MySQL 8 (crea las 3 bases con `init.sql`) y los servicios en los puertos 8081, 8082 y 8083. La primera vez tarda varios minutos.
- Está listo cuando los logs de los 3 servicios muestran `Started ...Application`.
- Apagar: `docker compose down` (con `-v` también borra los datos).

**Swagger de cada servicio** (con el backend levantado):

| Servicio | URL |
|---|---|
| predios | http://localhost:8081/swagger-ui.html |
| usuarios | http://localhost:8082/swagger-ui.html |
| mediciones | http://localhost:8083/swagger-ui.html |

Swagger no se actualiza solo: para ver datos nuevos, vuelve a pulsar **Execute** en el `GET` correspondiente.

**Prueba rápida:** con los servicios corriendo, `bash probar.sh` crea un predio, registra y loguea un usuario, sincroniza una medición y pide el resumen.

**Sin Docker (opcional):** levantar solo la base con `docker compose up mysql` y, en cada carpeta de servicio, ejecutar `mvn spring-boot:run` (requiere JDK 21 y Maven). Los servicios traen por defecto la conexión a `localhost:3306`.

**Datos de demostración** (se cargan solo si la tabla está vacía):
- predios: 3 predios, los mismos de la app, con `idLocal` 1, 2 y 3 para no duplicar al sincronizar.
- usuarios: las 2 cuentas demo.
- mediciones: 2 de ejemplo del predio 1.

## Cómo ejecutar la app

1. Abrir la carpeta `NutriExpert` en Android Studio (File > Open) y esperar el Gradle Sync (necesita internet la primera vez).
2. Ejecutar en un emulador o teléfono con Android 8.0 o superior (API 26).

### Conectar la app con los microservicios

Por defecto la sincronización puede estar simulada. Para que la app envíe de verdad al backend:

1. En `app/src/main/java/cl/duoc/agronutri/data/AgroRepository.kt` (companion object) dejar:
   ```kotlin
   const val USAR_BACKEND_REAL = true
   ```
   Con `false`, la sincronización se simula (espera 1 segundo y marca los registros como enviados) y nada llega a los servicios.
2. Levantar el backend (sección anterior) antes de abrir la app.
3. Usar el **emulador**: `HOST` en `data/remote/ApiService.kt` es `10.0.2.2`, el `localhost` del PC visto desde el emulador.
4. En un **teléfono real**, cambiar `HOST` por la IP del PC (por ejemplo `http://192.168.1.50`) y agregar esa IP en `res/xml/network_security_config.xml`.

**Cómo comprobar la conexión:**
1. En la app, crear un predio y registrar una medición. Con red y registros pendientes, aparece "Sincronizados N registro(s)".
2. En Swagger, ejecutar `GET /api/predios` (8081) y `GET /api/mediciones` (8083): deben aparecer los registros nuevos con su `idLocal`.
3. Entrar como asesor y validar la medición: tras sincronizar, `validada` pasa a `true`.
4. Crear una cuenta nueva y buscarla en `GET /api/usuarios` (8082).

La app solo envía los registros marcados como pendientes: lo creado antes de activar la bandera no se reenvía. Para probar, crear datos nuevos o borrar los datos de la app.

## Cuentas de demostración

Clave **Demo1234** para ambas:

| Perfil | Correo |
|---|---|
| Agricultor | `agricultor@demo.cl` |
| Asesor agrónomo | `asesor@demo.cl` |

El login compara también el perfil, así que hay que elegir el que corresponde al correo. Son cuentas de demostración: borrarlas antes de un uso real.

## Endpoints

### Microservicios propios

| Servicio (puerto) | Método y ruta | Descripción |
|---|---|---|
| predios (8081) | `GET /api/predios?nombre=` | Lista y busca predios |
| predios (8081) | `GET /api/predios/{id}` | Obtiene un predio |
| predios (8081) | `GET /api/predios/resumen` | Total de predios y superficie |
| predios (8081) | `POST /api/predios` | Crea un predio |
| predios (8081) | `PUT /api/predios/{id}` | Edita un predio |
| predios (8081) | `DELETE /api/predios/{id}` | Elimina un predio |
| predios (8081) | `POST /api/predios/sync` | Sincroniza predios desde la app |
| usuarios (8082) | `POST /api/usuarios/registro` | Registra un usuario |
| usuarios (8082) | `POST /api/usuarios/login` | Inicia sesión |
| usuarios (8082) | `GET /api/usuarios?rol=` | Lista usuarios |
| usuarios (8082) | `GET /api/usuarios/{id}` | Obtiene un usuario |
| usuarios (8082) | `PUT /api/usuarios/{id}` | Edita un usuario |
| usuarios (8082) | `DELETE /api/usuarios/{id}` | Elimina un usuario |
| mediciones (8083) | `GET /api/mediciones?predioId=` | Lista mediciones |
| mediciones (8083) | `GET /api/mediciones/{id}` | Obtiene una medición |
| mediciones (8083) | `GET /api/mediciones/resumen` | Resumen por cultivo y estado |
| mediciones (8083) | `POST /api/mediciones` | Crea una medición |
| mediciones (8083) | `POST /api/mediciones/sync` | Sincroniza mediciones desde la app |
| mediciones (8083) | `PATCH /api/mediciones/{id}/validar` | Valida una medición |
| mediciones (8083) | `DELETE /api/mediciones/{id}` | Elimina una medición |

Los endpoints `sync` son idempotentes (upsert por `idLocal`). Si una medición del lote es inválida, se rechaza todo el lote.

### Validaciones del backend (iguales a las de la app)

- Predio: nombre de 3 a 120 caracteres; superficie mayor que 0 y hasta 1000 ha.
- Medición: pH 3 a 10, CE 0 a 10, N y P y Mg 0 a 500, K y Ca 0 a 1000.
- Usuario: nombre de 3 a 100 caracteres, correo válido, clave de 8 o más con una mayúscula y un número.

## API externa: Open-Meteo

| Dato | Valor |
|---|---|
| API | [Open-Meteo](https://open-meteo.com), pronóstico gratuito y sin API key |
| URL base | `https://api.open-meteo.com/` (HTTPS) |
| Endpoint | `GET /v1/forecast` con `current` (temperatura, humedad, precipitación, código de clima, viento) y `daily` (máx., mín., lluvia y ET0), zona `America/Santiago`, 3 días |
| Código | `data/remote/ClimaApi.kt`, `data/ClimaRepository.kt`, `domain/Clima.kt`, `ui/viewmodel/ClimaViewModel.kt` |
| Pantallas | Tarjeta "Clima del predio" (`ui/components/TarjetaClima.kt`) en Registro de medición y en Recomendación |
| Avisos | Lluvia prevista (5 mm o más en 48 h) o demanda de agua alta (ET0 de 5 mm/día o más) |
| Ubicación | Latitud y longitud del predio (opcionales); sin coordenadas se usa Quillota como referencia |
| Sin red | La tarjeta lo indica y consulta sola al volver la conexión; el registro de mediciones sigue funcionando offline |

El clima es un dato en vivo: solo se muestra, no se guarda ni se sincroniza con los microservicios.

## APK firmado

El APK release se firma desde Gradle con la llave del repositorio:

1. La llave (PKCS12) está en `jks/firma` y sus datos en `keystore.properties`:
   ```properties
   storeFile=jks/firma
   storePassword=<clave del almacén>
   keyAlias=<alias>
   keyPassword=<clave de la llave>
   ```
2. `app/build.gradle.kts` define `signingConfigs { create("release") { ... } }`, que lee esos valores, y el build `release` usa `signingConfig = signingConfigs.getByName("release")`.
3. Generar el APK (en Windows, `gradlew.bat assembleRelease`):
   ```bash
   ./gradlew assembleRelease
   ```
   Queda en `app/build/outputs/apk/release/app-release.apk`. La copia entregada está en `app/release/app-release.apk`.

> Regenerar el APK release cada vez que cambie el código (por ejemplo, el clima o la bandera `USAR_BACKEND_REAL`): el APK entregado debe corresponder a la versión final del código.

Nota: la llave y sus claves están en el repositorio solo porque es un trabajo académico y lo pide la pauta; no se debe reutilizar para publicar una app real.

### Capturas

COMPLETAR: insertar la captura del APK firmado (`app/release/app-release.apk`) y la captura del archivo `jks/firma`.

## Pruebas

Pruebas unitarias en `app/src/test/java/cl/duoc/agronutri/`:

| Archivo | Qué prueba |
|---|---|
| `ValidacionTest.kt` | Reglas de predios, mediciones, correo y contraseña |
| `FertirriegoTest.kt` | Cálculo de dosis de fertirriego |
| `ClimaTest.kt` | Lógica del clima y sus avisos |

Ejecutar con `./gradlew test` (o desde Android Studio). Las reglas de validación viven centralizadas en `domain/Validacion.kt`; los ViewModels las usan y las pantallas solo muestran el error con el componente `CampoValidado`.

## Limitaciones conocidas

- Sin JWT: el login del backend devuelve los datos del usuario pero no un token, y los endpoints no exigen autenticación.
- Se usa http sin TLS (solo desarrollo). En producción: https y token.
- La app valida el login de forma local; `usuarios-service` solo recibe una copia del registro.
- La sincronización es de ida (app a servidor): los borrados hechos en la app no se reflejan en el backend.
- Los registros se identifican por `idLocal`: si dos teléfonos distintos usaran el mismo servidor, los ids de Room podrían chocar.
- Los requerimientos de fertirriego son datos ficticios.
- El backend no incluye pruebas automatizadas.

## Documentación adicional

- `docs/MEJORAS_NUTRIEXPERT.md`: detalle de las mejoras de la versión 2.
- `backend/README.md`: resumen del backend.
- `CONTRIBUTING.md`: flujo de ramas, issues y Pull Requests.
