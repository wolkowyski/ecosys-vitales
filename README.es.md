<div align="center">

<img src="docs/img/logo.svg" alt="Un pulso que recorre una línea" width="112">

# EcoSys Vitales

**El día a día de una residencia geriátrica, donde un cambio de medicación espera hasta que alguien lo aprueba.**

Una aplicación web para enfermería, cocina, recepción y administración: cada una ve su parte de cada residente.<br>Spring Boot, PostgreSQL y React, en una sola imagen de Docker.

<a href="#en-windows"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/es/download-windows-dark.svg"><img src="docs/img/es/download-windows-light.svg" alt="Correr en Windows" height="46"></picture></a>
<a href="#en-linux-y-macos"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/es/download-linux-dark.svg"><img src="docs/img/es/download-linux-light.svg" alt="Correr en Linux" height="46"></picture></a>

<a href="https://github.com/wolkowyski/ecosys-vitales/releases/latest"><img src="https://img.shields.io/github/v/release/wolkowyski/ecosys-vitales?style=flat-square&color=2E7466&label=versi%C3%B3n" alt="versión"></a>
<a href="https://github.com/wolkowyski/ecosys-vitales/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/wolkowyski/ecosys-vitales/ci.yml?branch=main&style=flat-square&label=tests" alt="tests"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/licencia-MIT-6e7681?style=flat-square" alt="licencia: MIT"></a>

<img src="https://img.shields.io/badge/Java%2025-B07219?style=flat-square&logo=openjdk&logoColor=white" alt="Java 25">
<img src="https://img.shields.io/badge/Spring%20Boot%204-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot 4">
<img src="https://img.shields.io/badge/PostgreSQL%2017-4169E1?style=flat-square&logo=postgresql&logoColor=white" alt="PostgreSQL 17">
<img src="https://img.shields.io/badge/Flyway-CC0200?style=flat-square&logo=flyway&logoColor=white" alt="Flyway">
<img src="https://img.shields.io/badge/React%2019-087EA4?style=flat-square&logo=react&logoColor=white" alt="React 19">
<img src="https://img.shields.io/badge/TypeScript-3178C6?style=flat-square&logo=typescript&logoColor=white" alt="TypeScript">
<img src="https://img.shields.io/badge/Mantine-1C7ED6?style=flat-square&logo=mantine&logoColor=white" alt="Mantine">
<img src="https://img.shields.io/badge/Testcontainers-17A6B2?style=flat-square&logo=testcontainers&logoColor=white" alt="Testcontainers">
<img src="https://img.shields.io/badge/Docker-2496ED?style=flat-square&logo=docker&logoColor=white" alt="Docker">
<img src="https://img.shields.io/badge/GitHub%20Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white" alt="GitHub Actions">

[English](README.md) · **Español**

[El problema](#-el-problema) &nbsp;·&nbsp;
[Qué hace](#-qué-hace) &nbsp;·&nbsp;
[Instalación](#-instalación) &nbsp;·&nbsp;
[Funciones](#-funciones) &nbsp;·&nbsp;
[Cómo funciona](#-cómo-funciona) &nbsp;·&nbsp;
[Del análisis al código](#-del-análisis-al-código) &nbsp;·&nbsp;
[Límites](#-límites)

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/approval-phone.webp">
  <img src="docs/img/approval.webp" alt="Desde el teléfono, una enfermera cambia la dosis de un medicamento de un comprimido a dos y escribe quién lo indicó. La ficha dice que el cambio está esperando. La jefa ve la dosis de antes y la nueva, la aprueba, y la ficha pasa a la versión 2" width="100%">
</picture>

<sub>Paola sube una dosis desde el teléfono. No cambia hasta que Marta compara las dos y la aprueba.</sub>

</div>

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/problem-dark.svg"><img src="docs/img/icons/problem-light.svg" alt="" width="26" align="absmiddle"></picture> El problema

Vitales cuida hasta 30 personas, y sus registros se llevan en papel y en Excel. En las [entrevistas](docs/tpi-2024/entrevistas), su gerente contó qué sale mal:

| <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/folder-dark.svg"><img src="docs/img/icons/folder-light.svg" alt="" width="36" align="absmiddle"></picture><br>¿Dónde está la ficha? | <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/branch-dark.svg"><img src="docs/img/icons/branch-light.svg" alt="" width="36" align="absmiddle"></picture><br>Cada área por su lado | <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/lock-dark.svg"><img src="docs/img/icons/lock-light.svg" alt="" width="36" align="absmiddle"></picture><br>Cocina lee de más |
|:---:|:---:|:---:|
| Los papeles se acumulan, y cuesta encontrar el historial clínico de un residente cuando hace falta. | Enfermería, cocina y administración llevan sus propias anotaciones, y se avisan por teléfono. | Los cocineros trabajan con una planilla de indicaciones médicas, aunque les alcanza con saber qué puede comer cada uno. |

Vitales es un caso ficticio que la cátedra de Análisis de Sistemas les dio a sus alumnos. El trabajo terminaba en los requisitos y el diseño; este es el sistema.

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/what-dark.svg"><img src="docs/img/icons/what-light.svg" alt="" width="26" align="absmiddle"></picture> Qué hace

<picture>
  <source media="(max-width: 600px) and (prefers-color-scheme: dark)" srcset="docs/img/es/file-phone-dark.svg">
  <source media="(max-width: 600px)" srcset="docs/img/es/file-phone-light.svg">
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/es/file-dark.svg">
  <img src="docs/img/es/file-light.svg" alt="El legajo de un residente tiene tres partes. Recepción registra la estadía y gerencia la confirma. Un enfermero propone cambios en la ficha médica y la jefa los aprueba. La jefa asigna la alimentación, y es la única parte que lee cocina" width="100%">
</picture>

Todos trabajan sobre el mismo residente, pero nadie ve más de lo que su trabajo necesita:

| Rol | Qué hace |
|---|---|
| **Gerencia** | Confirma ingresos, aprueba cambios clínicos y pedidos, finanzas, informes, usuarios |
| **Jefa de enfermería** | Asigna los enfermeros y las dietas, aprueba los cambios del equipo, pide medicamentos |
| **Enfermero/a** | Solo sus residentes: ficha, controles diarios, medicación que da |
| **Jefe de cocina y cocineros** | Qué cocinar para quién, el menú de la semana, los alimentos en stock |
| **Recepción** | Ingresos, lista de espera, turnos médicos, actividades, cuotas |
| **Administración** | Proveedor y precios de los pedidos, cuotas, actividades, usuarios, auditoría |

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/install-dark.svg"><img src="docs/img/icons/install-light.svg" alt="" width="26" align="absmiddle"></picture> Instalación

Hace falta [Docker](https://www.docker.com/products/docker-desktop/). La imagen ya está construida, y la demo trae 14 residentes y un mes de trabajo.

### En Windows

Con Docker Desktop abierto, en PowerShell:

```powershell
git clone https://github.com/wolkowyski/ecosys-vitales.git
cd ecosys-vitales
docker compose up -d --wait
start http://localhost:8080
```

### En Linux y macOS

```bash
git clone https://github.com/wolkowyski/ecosys-vitales.git
cd ecosys-vitales
docker compose up -d --wait
```

Abrí [localhost:8080](http://localhost:8080) y elegí un usuario de la lista. Todos tienen la contraseña `vitales`:

`gerente` · `jefa` · `enfermera` · `enfermero` · `cocina` · `cocinero` · `recepcion` · `administracion`

Si otro programa usa el puerto 8080, elegí otro antes: `$env:WEB_PORT=8090` en PowerShell, o `export WEB_PORT=8090`. `docker compose down -v` apaga todo y borra la base.

<details>
<summary><b>Con tus propios datos</b></summary>

Sin la demo, el primer arranque crea la cuenta `gerente` y escribe su contraseña temporal en el registro (`docker compose logs app`). El sistema solo le deja cambiar esa contraseña.

| Qué controla | Por defecto |
|---|---|
| Firma las sesiones: un texto al azar de 32 caracteres o más. Sin él, la aplicación no arranca<br>`JWT_SECRET` | ninguno |
| Usuarios públicos, datos inventados y clave pública<br>`DEMO_DATA` | `false` |
| La base PostgreSQL, como `jdbc:postgresql://host/base`<br>`DATABASE_URL` | la de Compose |
| `DATABASE_USER`, `DATABASE_PASSWORD` | `vitales` |
| Puerto dentro del contenedor<br>`PORT` | `8080` |

[`render.yaml`](render.yaml) prepara la misma imagen para [Render](https://render.com) con un PostgreSQL externo. Si su dirección es `postgresql://usuario:clave@host/base?sslmode=require`, `DATABASE_URL` es `jdbc:postgresql://host/base?sslmode=require`, y el usuario y la clave van aparte.

Para una copia: `docker compose exec db pg_dump -U vitales -Fc vitales > vitales.dump`.

</details>

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/features-dark.svg"><img src="docs/img/icons/features-light.svg" alt="" width="26" align="absmiddle"></picture> Funciones

### ¿Quién cambió esta medicación?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/record-phone.webp">
  <img src="docs/img/record.webp" alt="La ficha médica de Héctor: un cambio de medicación que espera aprobación, con la dosis de antes y la nueva, los datos actuales y el historial de versiones" width="100%">
</picture>

Cada cambio guarda la ficha entera como una versión nueva, con quién, cuándo y por qué. Se puede restaurar una anterior, y eso es una versión más: el historial nunca se reescribe. Si un enfermero toca diagnósticos, alergias, grupo sanguíneo o medicación, esa parte espera y el resto se guarda.

### ¿Hay una cama para ella?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/admission-phone.webp">
  <img src="docs/img/admission.webp" alt="Recepción registra a Norma. El sistema dice que falta su historial médico y no la registra hasta que está. Su cama aparece en amarillo en el mapa, la gerencia confirma el ingreso y pasa a verde" width="100%">
</picture>

El formulario solo ofrece habitaciones con una cama libre y nombra los documentos que faltan. La cama queda en amarillo hasta que la gerencia revisa los datos. Si no hay camas, la familia pasa a una lista de espera, y a recepción le llega un aviso cuando alguien se va.

### ¿Qué cocinamos hoy, y para quién?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/kitchen-phone.webp">
  <img src="docs/img/kitchen.webp" alt="La cocina del día: las cuatro comidas de cada dieta, y cada residente con su habitación, su dieta y sus restricciones" width="100%">
</picture>

Cocina ve habitaciones, dietas y restricciones. No puede abrir una ficha médica, y en los movimientos del stock el nombre de quien recibió un medicamento figura como reservado. Si una dieta especial no tiene menú para mañana, a las dos jefaturas les llega un aviso.

### ¿En qué quedó ese pedido?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/order-phone.webp">
  <img src="docs/img/order.webp" alt="Un pedido urgente de insulina. Administración elige el proveedor y carga los precios, la gerencia lo aprueba, se envía, se marca cada artículo al llegar y el stock pasa de 3 a 9" width="100%">
</picture>

Cada paso es de una persona, y el pedido dice a quién le toca. Al stock entra solo lo que llegó de verdad. Si veinte enfermeros toman los últimos diez comprimidos en el mismo momento, diez los reciben.

### ¿Lo puedo usar de parado, con el teléfono?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/phones-phone.webp">
  <img src="docs/img/phones.webp" alt="Cuatro pantallas en un teléfono: el inicio de una enfermera con las camas, los controles de un residente, la cocina del día y el stock de medicamentos" width="100%">
</picture>

Todas las pantallas entran en un teléfono, con las mismas funciones. La letra es [Atkinson Hyperlegible](https://www.brailleinstitute.org/freefont/), dibujada por el Braille Institute para que no se confundan los caracteres parecidos. El amarillo siempre es algo que espera a una persona, y el rojo queda para lo que está mal.

<table><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/notes-dark.svg"><img src="docs/img/icons/notes-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Controles&nbsp;diarios</b></td><td>Presión, pulso y temperatura, tratamientos e incidentes, con quién los anotó.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/activity-dark.svg"><img src="docs/img/icons/activity-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Agenda</b></td><td>Turnos médicos que no se superponen y actividades con cupo.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/bars-dark.svg"><img src="docs/img/icons/bars-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Cuotas&nbsp;e&nbsp;informes</b></td><td>Cuotas de cada mes, ingresos y egresos, ocupación, medicación usada. Cuatro listados van a Excel.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/terminal-dark.svg"><img src="docs/img/icons/terminal-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Chat</b></td><td>Un canal por área y uno para todos.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/shield-dark.svg"><img src="docs/img/icons/shield-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Segundo&nbsp;factor</b></td><td>Un código de seis números de una app de autenticación. Después de cinco errores hay que esperar.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/report-dark.svg"><img src="docs/img/icons/report-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Auditoría</b></td><td>Quién hizo qué y cuándo. No se puede editar ni borrar desde la aplicación.</td></tr></table>

<details>
<summary><b>El día de cada área</b></summary>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/today-phone.webp">
  <img src="docs/img/today.webp" alt="La primera pantalla de la gerencia: el mapa de camas, los cambios para aprobar, los turnos, el almuerzo de hoy y los pedidos abiertos" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/care-phone.webp">
  <img src="docs/img/care.webp" alt="Los controles diarios de Rosa, con sus signos vitales, y el formulario para agregar uno" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/menus-phone.webp">
  <img src="docs/img/menus.webp" alt="El menú de la semana para cada dieta" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/stock-phone.webp">
  <img src="docs/img/stock.webp" alt="El stock de medicamentos, con lo que falta y lo que vence pronto" width="100%">
</picture>

</details>

<details>
<summary><b>Recepción, administración y las cuentas</b></summary>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/residents-phone.webp">
  <img src="docs/img/residents.webp" alt="El listado de residentes, con habitación, dieta, médico, enfermero y estado" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/money-phone.webp">
  <img src="docs/img/money.webp" alt="Las cuotas del mes, y los ingresos y egresos de los últimos seis" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/reports-phone.webp">
  <img src="docs/img/reports.webp" alt="Los informes: ocupación, ingresos por mes, edades, medicación usada y actividad del personal" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/chat-phone.webp">
  <img src="docs/img/chat.webp" alt="El chat del área de enfermería" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/login-phone.webp">
  <img src="docs/img/login.webp" alt="La entrada, con los usuarios de la demo" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/second-factor-phone.webp">
  <img src="docs/img/second-factor.webp" alt="Activar el segundo factor: un código QR, una clave y los seis números" width="100%">
</picture>

</details>

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/how-dark.svg"><img src="docs/img/icons/how-light.svg" alt="" width="26" align="absmiddle"></picture> Cómo funciona

Un solo contenedor tiene todo: Spring Boot sirve la API y la aplicación de React ya compilada. Cada ruta nombra el permiso que pide, y la matriz entera está en [`Role.java`](backend/src/main/java/ar/edu/utn/frre/vitales/security/Role.java). El rol se lee de la base en cada pedido, así que desactivar una cuenta corta su sesión en el acto.

### Dos personas, una ficha

<picture>
  <source media="(max-width: 600px) and (prefers-color-scheme: dark)" srcset="docs/img/es/versions-phone-dark.svg">
  <source media="(max-width: 600px)" srcset="docs/img/es/versions-phone-light.svg">
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/es/versions-dark.svg">
  <img src="docs/img/es/versions-light.svg" alt="Un enfermero cambia una dosis que vio en la versión 4. La API bloquea la ficha, comprueba que siga en la versión 4 y guarda un pedido. Cuando la jefa aprueba, comprueba otra vez: si sigue en la 4 pasa a la versión 5, y si alguien la cambió en el medio, la aprobación se rechaza y nada cambia" width="100%">
</picture>

Si la ficha cambió después del pedido, la jefa estaría aprobando una decisión tomada con datos viejos, así que hay que volver a pedirlo. Un bloqueo de la fila protege también la última cama, un turno, el lugar en una actividad, la dieta y el cobro de una cuota.

### Las tablas alrededor de un residente

<picture>
  <source media="(max-width: 600px) and (prefers-color-scheme: dark)" srcset="docs/img/es/tables-phone-dark.svg">
  <source media="(max-width: 600px)" srcset="docs/img/es/tables-phone-light.svg">
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/es/tables-dark.svg">
  <img src="docs/img/es/tables-light.svg" alt="Las tablas alrededor de un residente: una habitación y un médico, los enfermeros a cargo, una ficha médica con sus versiones, los cambios para aprobar y los registros de cuidado, y las dietas en el tiempo" width="100%">
</picture>

Diez de las 27 tablas. [`docs/modelo.md`](docs/modelo.md) explica cómo cada clase del diseño pasó a ser una tabla, y por qué algunas cambiaron.

<details>
<summary><b>Cómo está organizado el código</b></summary>

```text
backend/src/main/java/…/vitales/
  residents/      ingresos, camas, lista de espera, enfermeros a cargo
  medical/        la ficha, sus versiones, aprobaciones, controles
  nutrition/      dietas, menús, la cocina del día
  inventory/      stock, movimientos, pedidos, proveedores
  agenda/         turnos y actividades
  billing/        cuotas y finanzas
  notifications/  avisos y recordatorios diarios
  chat/  reports/ el chat, el resumen y los archivos para Excel
  security/ users/ permisos, sesiones, segundo factor, cuentas
  demo/           los datos inventados
backend/src/main/resources/db/migration/   la base, con Flyway
frontend/src/     React: un archivo por pantalla
docs/             el trabajo de la facultad, el modelo y la trazabilidad
```

En cada área, un `Controller` recibe el pedido, un `Service` tiene las reglas y los `Repositories`, las consultas.

</details>

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/report-dark.svg"><img src="docs/img/icons/report-light.svg" alt="" width="26" align="absmiddle"></picture> Del análisis al código

Los requisitos se escribieron dos años antes que el código. La [matriz de trazabilidad](docs/trazabilidad.md) une cada uno con el código que lo hace y la prueba que lo comprueba: de 66, **56 están hechos, 6 en parte o de otra forma, y 4 quedaron afuera**. También enumera cinco contradicciones del documento original y cómo se leyó cada una.

| Trabajo | De quién |
|---|---|
| [Entrevistas](docs/tpi-2024/entrevistas) y [requisitos](docs/tpi-2024/1-ers), IEEE 830, 2024 | Grupo 13 de Análisis de Sistemas, UTN FRRe |
| [Casos de uso, modelo de dominio y diagrama de actividades](docs/tpi-2024/2-modelado), 2024 | el mismo grupo |
| [Modelo](docs/modelo.md), código y pruebas, 2026 | [Braian Wolkowyski](https://github.com/wolkowyski), integrante del grupo |

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/limits-dark.svg"><img src="docs/img/icons/limits-light.svg" alt="" width="26" align="absmiddle"></picture> Límites

- **No es para pacientes reales.** Nadie la auditó para datos de salud, y ninguna residencia la usa.
- **Los avisos quedan en el sistema.** No manda correos ni mensajes.
- **Algunos datos no tienen pantalla.** El teléfono, la habitación o la cuota de un residente, un médico nuevo y un proveedor nuevo solo se cambian por la API.
- **Un solo proceso.** La espera después de varias contraseñas incorrectas y los recordatorios diarios viven en la memoria de un único servidor.
- **No hay demo en línea.** Está lista para Render, pero hoy la forma de probarla es Docker.

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/dev-dark.svg"><img src="docs/img/icons/dev-light.svg" alt="" width="26" align="absmiddle"></picture> Contribuir

Hacen falta Docker, JDK 25 y Node 26.

```bash
docker compose up -d db          # PostgreSQL en el puerto 5434
cd backend
./mvnw spring-boot:run           # la API con la demo, en el puerto 8080. Windows: .\mvnw.cmd

cd ../frontend                   # en otra terminal
npm ci
npm run dev                      # la web, en el puerto 5173
```

`./mvnw test` corre 66 pruebas, 56 de ellas contra un PostgreSQL real que levanta Testcontainers: cada requisito, cada rol, pedidos que llegan juntos y las horas cerca de la medianoche. `node tests/pages.mjs`, en `frontend`, abre cada pantalla con cada rol, en computadora y en teléfono, y falla si algo se rompe, no entra o cuesta leerlo. Checkstyle y oxlint limitan además el tamaño de las funciones. GitHub Actions repite todo sobre la imagen de Docker.

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/license-dark.svg"><img src="docs/img/icons/license-light.svg" alt="" width="26" align="absmiddle"></picture> Licencia

[MIT](LICENSE) © 2026 Braian Leonel Wolkowyski, para el código.

La licencia no alcanza al trabajo de la facultad de [`docs/tpi-2024`](docs/tpi-2024). Es del Grupo 13 (K2.1) de Análisis de Sistemas, 2024, y se publica como se entregó: Elisa Alejandra Brites, Luka Edgardo Burgos Salvadeo, Ayrton Leonel Sabadini Cena, Alejandro Valentin Torres y Braian Leonel Wolkowyski.

<sub>Las imágenes se grabaron con la aplicación corriendo. Las personas y sus datos son inventados.</sub>
