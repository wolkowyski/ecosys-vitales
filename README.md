<div align="center">

<img src="docs/img/logo.svg" alt="A pulse that runs along a line" width="112">

# EcoSys Vitales

**The daily work of a home for the elderly, where a change of medication waits until somebody approves it.**

A web app for nursing, the kitchen, reception and the office: each one sees its part of every resident.<br>Spring Boot, PostgreSQL and React, in one Docker image. The interface is in Spanish.

<a href="#on-windows"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/en/download-windows-dark.svg"><img src="docs/img/en/download-windows-light.svg" alt="Run on Windows" height="46"></picture></a>
<a href="#on-linux-and-macos"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/en/download-linux-dark.svg"><img src="docs/img/en/download-linux-light.svg" alt="Run on Linux" height="46"></picture></a>

<a href="https://github.com/wolkowyski/ecosys-vitales/releases/latest"><img src="https://img.shields.io/github/v/release/wolkowyski/ecosys-vitales?style=flat-square&color=2E7466&label=version" alt="version"></a>
<a href="https://github.com/wolkowyski/ecosys-vitales/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/wolkowyski/ecosys-vitales/ci.yml?branch=main&style=flat-square&label=tests" alt="tests"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-6e7681?style=flat-square" alt="license: MIT"></a>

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

**English** · [Español](README.es.md)

[The problem](#-the-problem) &nbsp;·&nbsp;
[What it does](#-what-it-does) &nbsp;·&nbsp;
[Installation](#-installation) &nbsp;·&nbsp;
[Features](#-features) &nbsp;·&nbsp;
[How it works](#-how-it-works) &nbsp;·&nbsp;
[From the analysis to the code](#-from-the-analysis-to-the-code) &nbsp;·&nbsp;
[Limits](#-limits)

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/approval-phone.webp">
  <img src="docs/img/approval.webp" alt="On her phone, a nurse changes the dose of a medicine from one tablet to two and writes who indicated it. The record says that the change is waiting. The head nurse sees the dose before and after, approves it, and the record moves to version 2" width="100%">
</picture>

<sub>Paola raises a dose on her phone. It does not change until Marta compares both and approves.</sub>

</div>

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/problem-dark.svg"><img src="docs/img/icons/problem-light.svg" alt="" width="26" align="absmiddle"></picture> The problem

Vitales looks after up to 30 people, and its records are kept on paper and in Excel. In the [interviews](docs/tpi-2024/entrevistas), its manager described what goes wrong:

| <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/folder-dark.svg"><img src="docs/img/icons/folder-light.svg" alt="" width="36" align="absmiddle"></picture><br>Where is the record? | <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/branch-dark.svg"><img src="docs/img/icons/branch-light.svg" alt="" width="36" align="absmiddle"></picture><br>Every area on its own | <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/lock-dark.svg"><img src="docs/img/icons/lock-light.svg" alt="" width="36" align="absmiddle"></picture><br>The kitchen reads too much |
|:---:|:---:|:---:|
| Papers pile up, and it is hard to find the clinical history of a resident when it is needed. | Nursing, the kitchen and the office each keep their notes, and tell the others by phone. | The cooks work from a sheet with the medical indications, although they only need to know what each person can eat. |

Vitales is a fictional case that the course of Systems Analysis gave to its students. The project ended with the requirements and the design; this is the system.

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/what-dark.svg"><img src="docs/img/icons/what-light.svg" alt="" width="26" align="absmiddle"></picture> What it does

<picture>
  <source media="(max-width: 600px) and (prefers-color-scheme: dark)" srcset="docs/img/en/file-phone-dark.svg">
  <source media="(max-width: 600px)" srcset="docs/img/en/file-phone-light.svg">
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/en/file-dark.svg">
  <img src="docs/img/en/file-light.svg" alt="The file of a resident has three parts. Reception registers the stay and the manager confirms it. A nurse proposes changes to the medical record and the head nurse approves them. The head nurse assigns the diet, and it is the only part that the kitchen reads" width="100%">
</picture>

Everybody works on the same resident, but nobody sees more than their job needs:

| Role | What they do |
|---|---|
| **Manager** | Confirms admissions, approves clinical changes and orders, finances, reports, users |
| **Head nurse** | Assigns the nurses and the diets, approves the changes of the team, asks for medicines |
| **Nurse** | Only their own residents: record, daily checks, medicines given |
| **Head cook and cooks** | What to cook for whom, the menu of the week, the food in stock |
| **Reception** | Admissions, waiting list, medical appointments, activities, fees |
| **Administration** | Suppliers and prices of the orders, fees, activities, users, audit log |

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/install-dark.svg"><img src="docs/img/icons/install-light.svg" alt="" width="26" align="absmiddle"></picture> Installation

You need [Docker](https://www.docker.com/products/docker-desktop/). The image is already built, and the demo comes with 14 residents and a month of work.

### On Windows

With Docker Desktop open, in PowerShell:

```powershell
git clone https://github.com/wolkowyski/ecosys-vitales.git
cd ecosys-vitales
docker compose up -d --wait
start http://localhost:8080
```

### On Linux and macOS

```bash
git clone https://github.com/wolkowyski/ecosys-vitales.git
cd ecosys-vitales
docker compose up -d --wait
```

Open [localhost:8080](http://localhost:8080) and pick a user from the list. All of them have the password `vitales`:

`gerente` · `jefa` · `enfermera` · `enfermero` · `cocina` · `cocinero` · `recepcion` · `administracion`

If something else uses port 8080, set another one first: `$env:WEB_PORT=8090` in PowerShell, or `export WEB_PORT=8090`. `docker compose down -v` stops everything and deletes the database.

<details>
<summary><b>With your own data</b></summary>

Without the demo, the first start creates the account `gerente` and writes its temporary password in the log (`docker compose logs app`). The system only lets it change that password.

| What it controls | Default |
|---|---|
| Signs the sessions: a random text of 32 characters or more. Without it, the app does not start<br>`JWT_SECRET` | none |
| Public users, invented data and a public key<br>`DEMO_DATA` | `false` |
| The PostgreSQL database, as `jdbc:postgresql://host/base`<br>`DATABASE_URL` | the one of Compose |
| `DATABASE_USER`, `DATABASE_PASSWORD` | `vitales` |
| Port inside the container<br>`PORT` | `8080` |

[`render.yaml`](render.yaml) prepares the same image for [Render](https://render.com) with an external PostgreSQL. If its address is `postgresql://user:password@host/base?sslmode=require`, then `DATABASE_URL` is `jdbc:postgresql://host/base?sslmode=require`, and the user and the password go apart.

For a backup: `docker compose exec db pg_dump -U vitales -Fc vitales > vitales.dump`.

</details>

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/features-dark.svg"><img src="docs/img/icons/features-light.svg" alt="" width="26" align="absmiddle"></picture> Features

### Who changed this medication?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/record-phone.webp">
  <img src="docs/img/record.webp" alt="The medical record of Héctor: a change of medication that waits for approval, with the dose before and after, the current data, and the history of versions" width="100%">
</picture>

Every change keeps the whole record as a new version, with who, when and why. An old version can be restored, and that is one more version: the history is never rewritten. When a nurse touches diagnoses, allergies, blood type or medication, that part waits and the rest is saved.

### Is there a bed for her?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/admission-phone.webp">
  <img src="docs/img/admission.webp" alt="Reception registers Norma. The system says that her medical history is missing and does not register her until it is there. Her bed shows in yellow on the map, the manager confirms the admission, and it turns green" width="100%">
</picture>

The form only offers rooms with a free bed and names the documents that are missing. The bed stays yellow until the manager reviews the data. With no beds left, the family goes on a waiting list, and reception hears when somebody leaves.

### What do we cook today, and for whom?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/kitchen-phone.webp">
  <img src="docs/img/kitchen.webp" alt="The kitchen of the day: the four meals of each diet, and each resident with their room, diet and restrictions" width="100%">
</picture>

The kitchen sees rooms, diets and restrictions. It cannot open a medical record, and in the movements of the stock the name of whoever took a medicine shows as reserved. If a special diet has no menu for tomorrow, both heads get a notice.

### Where is that order?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/order-phone.webp">
  <img src="docs/img/order.webp" alt="An urgent order of insulin. Administration picks the supplier and writes the prices, the manager approves it, it is sent, each item is marked when it arrives, and the stock goes from 3 to 9" width="100%">
</picture>

Each step belongs to one person, and the order says whose turn it is. Only what really arrived goes into the stock. If twenty nurses take the last ten tablets at the same moment, exactly ten get them.

### Can I use it standing up, on a phone?

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/phones-phone.webp">
  <img src="docs/img/phones.webp" alt="Four screens on a phone: the first page of a nurse with the beds, the daily checks of a resident, the kitchen of the day and the stock of medicines" width="100%">
</picture>

Every page fits on a phone, with the same functions. The letter is [Atkinson Hyperlegible](https://www.brailleinstitute.org/freefont/), drawn by the Braille Institute so that similar characters are not mistaken for each other. Yellow always means that something waits for a person, and red is kept for what is wrong.

<table><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/notes-dark.svg"><img src="docs/img/icons/notes-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Daily&nbsp;checks</b></td><td>Blood pressure, pulse and temperature, treatments and incidents, with who wrote them.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/activity-dark.svg"><img src="docs/img/icons/activity-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Agenda</b></td><td>Medical appointments that do not overlap, and activities with a limited number of places.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/bars-dark.svg"><img src="docs/img/icons/bars-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Fees&nbsp;and&nbsp;reports</b></td><td>Fees of each month, income and expenses, occupancy, medicines used. Four lists go to Excel.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/terminal-dark.svg"><img src="docs/img/icons/terminal-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Chat</b></td><td>One channel for each area and one for everybody.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/shield-dark.svg"><img src="docs/img/icons/shield-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Second&nbsp;factor</b></td><td>A six-digit code from an authenticator app. After five wrong ones there is a wait.</td></tr><tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/report-dark.svg"><img src="docs/img/icons/report-light.svg" alt="" width="22" align="absmiddle"></picture> &nbsp;<b>Audit&nbsp;log</b></td><td>Who did what and when. It cannot be edited or deleted from the app.</td></tr></table>

<details>
<summary><b>The day of each area</b></summary>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/today-phone.webp">
  <img src="docs/img/today.webp" alt="The first page of the manager: the map of beds, the changes to approve, the appointments, the lunch of today and the open orders" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/care-phone.webp">
  <img src="docs/img/care.webp" alt="The daily checks of Rosa, with her vital signs, and the form to add one" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/menus-phone.webp">
  <img src="docs/img/menus.webp" alt="The menu of the week for each diet" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/stock-phone.webp">
  <img src="docs/img/stock.webp" alt="The stock of medicines, with what is low and what expires soon" width="100%">
</picture>

</details>

<details>
<summary><b>Reception, the office and the accounts</b></summary>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/residents-phone.webp">
  <img src="docs/img/residents.webp" alt="The list of residents, with room, diet, doctor, nurse and state" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/money-phone.webp">
  <img src="docs/img/money.webp" alt="The fees of the month, and the income and expenses of the last six" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/reports-phone.webp">
  <img src="docs/img/reports.webp" alt="The reports: occupancy, admissions by month, ages, medicines used and activity of the staff" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/chat-phone.webp">
  <img src="docs/img/chat.webp" alt="The chat of the nursing area" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/login-phone.webp">
  <img src="docs/img/login.webp" alt="The sign-in page, with the users of the demo" width="100%">
</picture>

<picture>
  <source media="(max-width: 600px)" srcset="docs/img/second-factor-phone.webp">
  <img src="docs/img/second-factor.webp" alt="Turning on the second factor: a QR code, a key and the six digits" width="100%">
</picture>

</details>

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/how-dark.svg"><img src="docs/img/icons/how-light.svg" alt="" width="26" align="absmiddle"></picture> How it works

One container has everything: Spring Boot serves the API and the built React app. Each route names the permission it needs, and the whole matrix is in [`Role.java`](backend/src/main/java/ar/edu/utn/frre/vitales/security/Role.java). The role is read from the database on every request, so disabling an account closes its session at once.

### Two people, one record

<picture>
  <source media="(max-width: 600px) and (prefers-color-scheme: dark)" srcset="docs/img/en/versions-phone-dark.svg">
  <source media="(max-width: 600px)" srcset="docs/img/en/versions-phone-light.svg">
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/en/versions-dark.svg">
  <img src="docs/img/en/versions-light.svg" alt="A nurse changes a dose that they saw on version 4. The API locks the record, checks that it is still version 4 and saves a request. When the head nurse approves, it checks again: if the record is still version 4 it becomes version 5, and if somebody changed it in between, the approval is refused and nothing changes" width="100%">
</picture>

If the record changed after the nurse asked, the head nurse would be approving a decision taken on old data, so it has to be asked for again. A lock on the row also protects the last bed, an appointment, the place in an activity, the diet and the charge of a fee.

### The tables around a resident

<picture>
  <source media="(max-width: 600px) and (prefers-color-scheme: dark)" srcset="docs/img/en/tables-phone-dark.svg">
  <source media="(max-width: 600px)" srcset="docs/img/en/tables-phone-light.svg">
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/en/tables-dark.svg">
  <img src="docs/img/en/tables-light.svg" alt="The tables around a resident: a room and a doctor, the nurses in charge, one medical record with its versions, the changes to approve and the care notes, and the diets over time" width="100%">
</picture>

Ten of the 27 tables. [`docs/modelo.md`](docs/modelo.md) (in Spanish) explains how each class of the design became a table, and why some of them changed.

<details>
<summary><b>How the code is organized</b></summary>

```text
backend/src/main/java/…/vitales/
  residents/      admissions, beds, waiting list, nurses in charge
  medical/        the record, its versions, approvals, daily checks
  nutrition/      diets, menus, the kitchen of the day
  inventory/      stock, movements, orders, suppliers
  agenda/         appointments and activities
  billing/        fees and finances
  notifications/  notices and the daily reminders
  chat/  reports/ the chat, the summary and the files for Excel
  security/ users/ permissions, sessions, second factor, accounts
  demo/           the invented data
backend/src/main/resources/db/migration/   the database, with Flyway
frontend/src/     React: one file for each page
docs/             the university project, the model and the traceability
```

In each area a `Controller` receives the request, a `Service` has the rules and the `Repositories` have the queries.

</details>

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/report-dark.svg"><img src="docs/img/icons/report-light.svg" alt="" width="26" align="absmiddle"></picture> From the analysis to the code

The requirements were written two years before the code. The [traceability matrix](docs/trazabilidad.md) links each one to the code that does it and the test that checks it: of 66, **56 are done, 6 partly or in another way, and 4 were left out**. It also lists five contradictions of the original document and how each one was read.

| Work | Who |
|---|---|
| [Interviews](docs/tpi-2024/entrevistas) and [requirements](docs/tpi-2024/1-ers), IEEE 830, 2024 | Group 13 of Systems Analysis, UTN FRRe |
| [Use cases, domain model and activity diagram](docs/tpi-2024/2-modelado), 2024 | the same group |
| [Model](docs/modelo.md), code and tests, 2026 | [Braian Wolkowyski](https://github.com/wolkowyski), member of the group |

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/limits-dark.svg"><img src="docs/img/icons/limits-light.svg" alt="" width="26" align="absmiddle"></picture> Limits

- **Not for real patients.** Nobody audited it for health data, and no residence uses it.
- **Notices stay inside the system.** It does not send e-mails or messages.
- **No screen for some data.** The phone, the room or the fee of a resident, a new doctor and a new supplier can only be changed through the API.
- **One process.** The wait after several wrong passwords and the daily reminders live in the memory of a single server.
- **No online demo.** It is ready for Render, but today the way to try it is Docker.

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/dev-dark.svg"><img src="docs/img/icons/dev-light.svg" alt="" width="26" align="absmiddle"></picture> Contributing

You need Docker, JDK 25 and Node 26.

```bash
docker compose up -d db          # PostgreSQL on port 5434
cd backend
./mvnw spring-boot:run           # the API with the demo, on port 8080. Windows: .\mvnw.cmd

cd ../frontend                   # in another terminal
npm ci
npm run dev                      # the web, on port 5173
```

`./mvnw test` runs 66 tests, 56 of them against a real PostgreSQL that Testcontainers starts: each requirement, each role, requests that arrive together and the hours around midnight. `node tests/pages.mjs`, in `frontend`, opens every page with every role on a computer and on a phone, and fails if something breaks, does not fit or is hard to read. Checkstyle and oxlint also limit the size of the functions. GitHub Actions repeats all of it on the Docker image.

## <picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/icons/license-dark.svg"><img src="docs/img/icons/license-light.svg" alt="" width="26" align="absmiddle"></picture> License

[MIT](LICENSE) © 2026 Braian Leonel Wolkowyski, for the code.

The license does not cover the university project in [`docs/tpi-2024`](docs/tpi-2024). It belongs to Group 13 (K2.1) of Systems Analysis, 2024, and is published as it was handed in: Elisa Alejandra Brites, Luka Edgardo Burgos Salvadeo, Ayrton Leonel Sabadini Cena, Alejandro Valentin Torres and Braian Leonel Wolkowyski.

<sub>The pictures were recorded from the running app. The people and their data are invented.</sub>
