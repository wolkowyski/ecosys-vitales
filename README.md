# EcoSys Vitales

[![CI](https://github.com/wolkowyski/ecosys-vitales/actions/workflows/ci.yml/badge.svg)](https://github.com/wolkowyski/ecosys-vitales/actions/workflows/ci.yml)
[![Java](https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![React](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)](https://react.dev/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Sistema de gestión para **Vitales**, una residencia geriátrica: ingreso de residentes y camas, fichas médicas con historial de versiones y aprobación de cambios sensibles, cocina y dietas, inventario de medicamentos y alimentos, pedidos a proveedores, turnos médicos, actividades, cuotas, chat por área e informes.

Es la **implementación del ERS (IEEE 830) y del modelado** que hicimos en el TPI de **Análisis de Sistemas de Información** (UTN FRRe, 2024). En la materia el trabajo terminaba en el análisis y el diseño; acá está el sistema funcionando, con una [matriz de trazabilidad](docs/trazabilidad.md) que conecta cada requisito con el código que lo implementa y la prueba que lo verifica.

> Vitales es un **escenario ficticio** que planteó la cátedra. El Dr. Anchorena, el personal y los residentes de la demo son inventados.

![Pantalla "Hoy" de la gerencia: mapa de camas, cambios clínicos para aprobar, turnos y pedidos](docs/capturas/hoy-gerencia.png)

---

## Del análisis al código

| Etapa | Cuándo | Dónde |
|---|---|---|
| Entrevistas, ERS (requisitos de usuario, de software y no funcionales) | 2024, TPI N.º 1, Grupo 13 (K2.1) | [`docs/tpi-2024/1-ers/`](docs/tpi-2024/1-ers), [`entrevistas/`](docs/tpi-2024/entrevistas) |
| Casos de uso de negocio y de sistema, modelo de dominio, diagrama de actividades | 2024, TPI N.º 2 | [`docs/tpi-2024/2-modelado/`](docs/tpi-2024/2-modelado) |
| Del modelo de dominio a la base de datos | 2026 | [`docs/modelo.md`](docs/modelo.md) |
| Implementación, pruebas y Docker | 2026 | este repositorio |
| Requisito → código → prueba | 2026 | [`docs/trazabilidad.md`](docs/trazabilidad.md) |

**ERS y modelado (2024):** Grupo 13 de Análisis de Sistemas de Información (K2.1), del que formé parte.
**Implementación (2026):** Braian Leonel Wolkowyski.

De las 66 filas de la matriz (requisitos de software, no funcionales y casos de uso), **57 están implementadas, 5 de otra forma o en parte y 4 quedaron fuera del alcance** (backups y disponibilidad, que son de la infraestructura; la integración con un sistema hospitalario que no existía, y el mantenimiento, que ningún requisito pedía). La matriz también explica cinco inconsistencias del ERS original, como RU7 y RU10 con los títulos intercambiados. Lo que el sistema no hace está en [Límites](#límites).

## Qué hace cada área

| Rol | Qué ve y qué hace |
|---|---|
| **Gerente** | Pantalla *Hoy* con el mapa de camas y lo pendiente. Confirma los ingresos, aprueba cambios clínicos y pedidos a proveedores, ve finanzas, informes, usuarios y auditoría |
| **Jefa de enfermería** | Asigna enfermeros a cada residente, aprueba los cambios sensibles de su equipo, define las dietas, maneja el stock de medicamentos y pide reposición |
| **Enfermero/a** | Solo ve a **sus** residentes asignados. Edita la ficha (los cambios sensibles esperan aprobación), registra controles y signos vitales, usa medicación del stock |
| **Jefe de cocina y cocineros** | *Cocina del día*: qué dieta tiene cada residente y sus restricciones, **sin ver datos clínicos**. Cargan el menú semanal; el jefe pide alimentos |
| **Recepción** | Registra ingresos (con validación de cama libre, DNI repetido y documentación), lista de espera, turnos médicos, inscripción a actividades, cobro de cuotas |
| **Administración** | Completa proveedor y precios de los pedidos, los envía y los recibe; cuotas, actividades, usuarios, informes y auditoría |

Todas las áreas tienen el **chat** de su área y el general, avisos automáticos y *Mi cuenta* con segundo factor.

**Lo más interesante**, detallado en [`docs/modelo.md`](docs/modelo.md):
- **Ficha médica versionada.** Cada cambio guarda la ficha completa; se ve quién cambió qué y se puede restaurar una versión anterior (que crea una nueva: el historial nunca se reescribe).
- **Cambios sensibles con aprobación.** Si un enfermero cambia diagnósticos, alergias, grupo sanguíneo o medicación, eso queda pendiente y lo demás se guarda. La jefa o el gerente ven el antes y el después y aprueban o rechazan. Si la ficha cambió mientras tanto, la aprobación se rechaza en lugar de aplicar algo pensado sobre datos viejos.
- **Ediciones simultáneas.** Si dos personas editan la misma ficha, la segunda recibe un aviso para recargar en vez de pisar el cambio de la primera.
- **Stock sin números negativos.** Si veinte enfermeros toman a la vez las últimas diez unidades, se aceptan exactamente diez (hay una prueba que lo hace con hilos reales).
- **Segundo factor** con Google Authenticator o similar: TOTP (RFC 6238) implementado y probado con los vectores del RFC.
- **Avisos diarios sin duplicados:** stock bajo, vencimientos, dietas especiales sin menú para mañana, cambios y pedidos para aprobar, ingresos para confirmar, cuotas vencidas, turnos de mañana.

## Arquitectura

Una sola imagen Docker: Spring Boot sirve la API en `/api` y también el build de React, así el sistema se despliega como un único servicio.

```mermaid
flowchart LR
    U["Navegador o celular<br/>React + Mantine"] -- "HTTPS + JWT<br/>(login con TOTP opcional)" --> SEC
    subgraph APP["Contenedor ecosys-vitales"]
        SEC["Spring Security<br/>permisos por rol"] --> API["Controladores REST<br/>por área"]
        API --> SRV["Servicios<br/>ficha versionada · aprobaciones<br/>stock · pedidos · alertas diarias"]
        SPA["Build de React<br/>(archivos estáticos)"]
    end
    SRV -- "JPA + bloqueo de filas" --> DB[("PostgreSQL 17<br/>esquema con Flyway")]
```

- **Permisos:** cada endpoint declara el permiso que exige (`@PreAuthorize("hasAuthority('records.approve')")`), y la matriz rol → permisos está en un solo lugar ([`Role.java`](backend/src/main/java/ar/edu/utn/frre/vitales/security/Role.java)). El frontend usa la misma lista para mostrar u ocultar pantallas, pero la autorización real ocurre en la API.
- **Datos clínicos separados:** la cocina trabaja con un endpoint propio que devuelve la dieta y las restricciones del residente, sin diagnósticos ni alergias.
- **Concurrencia en la base:** bloqueo pesimista (`PESSIMISTIC_WRITE`) en stock, fichas, turnos y cuotas, y un `CHECK (quantity >= 0)` como red de seguridad.

## Capturas

| Ficha médica con un cambio esperando aprobación | Aprobaciones: antes y después |
|---|---|
| ![Ficha médica](docs/capturas/ficha-medica.png) | ![Aprobaciones](docs/capturas/aprobaciones.png) |
| **Cocina del día (sin datos clínicos)** | **Menú semanal por dieta** |
| ![Cocina](docs/capturas/cocina.png) | ![Menús](docs/capturas/menus.png) |
| **Pedidos: de la jefatura al stock** | **Informes** |
| ![Pedidos](docs/capturas/pedidos.png) | ![Informes](docs/capturas/informes.png) |
| **Registrar ingreso** | **Segundo factor con código QR** |
| ![Ingreso](docs/capturas/ingreso.png) | ![Segundo factor](docs/capturas/segundo-factor.png) |

<img src="docs/capturas/celular-enfermeria.png" alt="La pantalla de inicio de una enfermera en el celular" width="260" align="right">

Más capturas en [`docs/capturas/`](docs/capturas): residentes, cuidados, inventario, cuotas, chat y login.

**Identidad visual.** Verde eucalipto para la interfaz, caléndula para lo que espera a alguien (ingresos por confirmar, aprobaciones, cuotas pendientes) y rojo solo para alertas reales. La tipografía es **Atkinson Hyperlegible Next**, diseñada por el Braille Institute para leerse bien: el personal la lee en una tablet en medio del turno. El único adorno es la línea de pulso bajo cada título.

La interfaz se adapta al celular (RSW 1.7.1).

<br clear="right">

## Cómo ejecutarlo

### Con Docker (recomendado)

```bash
docker compose up
```

Abrí <http://localhost:8080>. Compose descarga la imagen publicada en [GitHub Container Registry](https://github.com/wolkowyski/ecosys-vitales/pkgs/container/ecosys-vitales), crea la base, Flyway aplica las migraciones y se cargan los datos de demostración. Para construir la imagen desde el código: `docker compose up --build`.

### Usuarios de prueba

Todos usan la contraseña `vitales`:

| Usuario | Rol |
|---|---|
| `gerente` | Gerente (Dr. Luis Anchorena) |
| `jefa` | Jefa de enfermería |
| `enfermera`, `enfermero`, `enfermero3` | Enfermería (cada uno con sus residentes asignados) |
| `cocina` | Jefe de cocina |
| `cocinero` | Cocinera |
| `recepcion` | Recepcionista |
| `administracion` | Administración |

La demo ya trae situaciones para probar: un ingreso esperando confirmación, un cambio de medicación pendiente de aprobación, una dieta especial sin menú para mañana, stock bajo, pedidos en distintos estados y cuotas sin cobrar.

### Para desarrollar

Hace falta JDK 25, Node 26 y Docker.

```bash
docker compose up -d db              # PostgreSQL 17 en el puerto 5434

cd backend
./mvnw spring-boot:run               # API en :8080 (en Windows: mvnw.cmd)

cd ../frontend
npm install
npm run dev                          # interfaz en :5173 (usa la API de :8080)
```

## Pruebas

```bash
cd backend
./mvnw test
```

Son **36 pruebas**. **30 son de integración**: levantan la aplicación completa contra **PostgreSQL real** con Testcontainers (necesitan Docker). Los nombres indican el requisito que verifican, por ejemplo `rsw_1_2_2_aNurseOnlySeesTheResidentsAssignedToThem`. Las otras **6 son unitarias**.
- [`SecurityTest`](backend/src/test/java/ar/edu/utn/frre/vitales/SecurityTest.java): roles, contraseñas, segundo factor de punta a punta.
- [`ResidentsTest`](backend/src/test/java/ar/edu/utn/frre/vitales/ResidentsTest.java): ingreso, validaciones, confirmación, cocina sin datos clínicos.
- [`MedicalRecordTest`](backend/src/test/java/ar/edu/utn/frre/vitales/MedicalRecordTest.java): versiones, aprobaciones, restauración, ediciones simultáneas.
- [`InventoryOrdersTest`](backend/src/test/java/ar/edu/utn/frre/vitales/InventoryOrdersTest.java): stock por área, aviso de stock bajo, el flujo completo de un pedido y la prueba de concurrencia.
- [`AdministrationTest`](backend/src/test/java/ar/edu/utn/frre/vitales/AdministrationTest.java): cuotas, turnos sin superposición, cupos, chat, informes y avisos.
- [`WebRoutesTest`](backend/src/test/java/ar/edu/utn/frre/vitales/WebRoutesTest.java): las rutas de React devuelven la página, y los archivos compilados y la API no.
- [`TotpServiceTest`](backend/src/test/java/ar/edu/utn/frre/vitales/security/TotpServiceTest.java), unitaria: los vectores de prueba del RFC 6238.
- [`AppPropertiesTest`](backend/src/test/java/ar/edu/utn/frre/vitales/common/AppPropertiesTest.java), unitaria: sin la demo, la app no arranca con el `JWT_SECRET` de desarrollo.

Mientras se escribían, las pruebas encontraron dos errores reales: el login en dos pasos rechazaba códigos correctos (Spring inyectaba el decodificador de tokens equivocado) y la descarga de informes fallaba al auditarse dentro de una transacción de solo lectura. Un tercero apareció al sacar las capturas con el build de producción (las rutas del frontend devolvían la página en lugar de los scripts) y ahora tiene su propia prueba, `WebRoutesTest`. El cuarto lo encontró un recorrido automático de todas las pantallas con cada rol: recepción no podía listar los tipos de alimentación, así que no podía completar un ingreso. La prueba de ingreso pedía las dietas como gerente y por eso no lo veía; ahora las pide como recepción.

En cada push, GitHub Actions corre las pruebas del backend, `oxlint` y el build con chequeo de tipos del frontend, y después levanta la imagen Docker con PostgreSQL y espera a que `/actuator/health` responda. Con cada tag `v*` se publica la imagen en GHCR. Dependabot propone las actualizaciones de Maven, npm, Docker y Actions.

## Estructura

```text
ecosys-vitales/
├── backend/                       Spring Boot 4, Java 25
│   └── src/main/java/ar/edu/utn/frre/vitales/
│       ├── security/              roles y permisos, JWT, segundo factor (TOTP)
│       ├── users/                 login, cuentas, contraseñas
│       ├── residents/             ingreso, camas, lista de espera, enfermeros asignados
│       ├── medical/               ficha versionada, aprobaciones, registros de cuidado
│       ├── nutrition/             dietas, menús, cocina del día
│       ├── inventory/             stock, movimientos, pedidos, proveedores
│       ├── agenda/                turnos médicos y actividades
│       ├── billing/               cuotas y finanzas
│       ├── chat/  notifications/  chat por área, avisos y alertas diarias
│       ├── reports/               informes y descargas CSV
│       └── demo/                  datos de demostración
│   └── src/main/resources/db/migration/   esquema (Flyway)
├── frontend/                      React 19 + TypeScript + Mantine
├── docs/
│   ├── tpi-2024/                  ERS, modelado, diagramas, entrevistas y presentación (2024)
│   ├── modelo.md                  modelo de dominio → base de datos, concurrencia
│   ├── trazabilidad.md            requisito → código → prueba
│   └── capturas/
├── Dockerfile                     una sola imagen: Spring Boot sirve la API y el build de React
└── compose.yaml
```

## Configuración

| Variable | Para qué | Valor por defecto |
|---|---|---|
| `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` | Conexión a PostgreSQL | la base de `compose.yaml` |
| `JWT_SECRET` | Firma de las sesiones (32 caracteres o más) | uno de desarrollo, que es público; con `DEMO_DATA=false` la app no arranca si no se cambia (en Render se genera solo) |
| `DEMO_DATA` | Cargar la demo si la base está vacía | `true` |
| `PORT` | Puerto HTTP | `8080` |

**Copias de seguridad (RSW 1.1.7):** `pg_dump "postgresql://vitales:vitales@localhost:5434/vitales" -Fc -f vitales-$(date +%F).dump`.

## Deploy

[`render.yaml`](render.yaml) despliega la app en [Render](https://render.com) como un único servicio Docker, con la base PostgreSQL en [Neon](https://neon.tech) (plan gratuito).

1. **Neon.** Crear un proyecto y copiar la *connection string*, que tiene esta forma: `postgresql://USUARIO:CLAVE@HOST/BASE?sslmode=require`.
2. **Render.** Ir a *New → Blueprint* y elegir este repositorio. Render pide tres valores, que salen de esa misma URL:

   | Variable | Valor |
   |---|---|
   | `DATABASE_URL` | `jdbc:postgresql://HOST/BASE?sslmode=require` (la misma URL con `jdbc:` adelante y sin usuario ni clave) |
   | `DATABASE_USER` | `USUARIO` |
   | `DATABASE_PASSWORD` | `CLAVE` |

   Si la URL de Neon trae `&channel_binding=require`, se puede quitar: es una opción de `psql`, no del driver JDBC. `JWT_SECRET` lo genera Render solo.
3. **Arranque.** El contenedor aplica las migraciones de Flyway y, si la base está vacía, carga la demo (usuarios con clave `vitales`).

El plan gratuito de Render apaga el servicio después de un rato sin uso. La primera visita después de eso tarda alrededor de un minuto, mientras arranca la JVM.

## Límites

Lo que este sistema **no** hace, para no prometer de más:
- **Escenario ficticio:** no lo usa una residencia real y los datos de la demo son inventados. No pasó por una validación de seguridad o de privacidad para datos de salud reales.
- **Fuera de alcance:** backups y alta disponibilidad (son de la infraestructura; el README explica `pg_dump`) y la integración con un sistema hospitalario.
- **Sin envío de correos ni SMS:** los avisos se ven dentro del sistema.
- **Frontend sin pruebas automáticas propias:** las reglas se prueban en la API (30 pruebas de integración), y la interfaz se revisa con el build tipado y con un recorrido de todas las pantallas por rol.

## Licencia

El código es [MIT](LICENSE). Los documentos de [`docs/tpi-2024/`](docs/tpi-2024) son el trabajo original del Grupo 13 y se publican tal como se entregaron.
