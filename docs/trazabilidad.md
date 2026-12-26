# Trazabilidad: del ERS de 2024 al sistema

Cada requisito del [ERS](tpi-2024/1-ers/) (TPI 1) y cada caso de uso del [modelado](tpi-2024/2-modelado/) (TPI 2), con dónde quedó implementado y qué test lo verifica.

✅ implementado · 🟡 implementado con otra forma o en parte (se explica) · ⛔ fuera del alcance (se explica)

## Requisitos de usuario y de software

### RU1. Gestión de residentes (recepción y enfermería registran residentes)

| Requisito | Estado | Dónde | Test |
|---|---|---|---|
| RSW 1.1.1 Formulario de ingreso con datos personales y médicos | ✅ | Pantalla *Registrar ingreso* (`Admission.tsx`), `POST /api/residents` | `ResidentsTest.rsw_1_1_admissionIsReviewedAndConfirmedByTheManager` |
| RSW 1.1.2 Campos claramente etiquetados | ✅ | Formulario por secciones; los errores de validación dicen qué campo falla | `ResidentsTest.invalidDataIsExplainedField` |
| RSW 1.1.3 El gerente revisa y confirma antes de dar por bueno el ingreso | 🟡 | El residente se guarda en estado *Falta confirmar* y la gerencia lo confirma (`POST /residents/{id}/confirm`). Guardarlo recién después de la revisión perdería la carga si el gerente no está; así queda registrado y marcado | mismo test |
| RSW 1.1.4 / 1.1.5 Base relacional con relaciones adecuadas | ✅ | PostgreSQL 17, migración `V1__esquema.sql` con claves foráneas, `CHECK` y `UNIQUE` | todos los tests corren contra PostgreSQL real (Testcontainers) |
| RSW 1.1.6 Validaciones para evitar duplicados | ✅ | DNI único (409), cama libre aunque dos personas la pidan a la vez, documentación completa (422 con la lista de lo que falta) | `rsw_1_1_6_duplicateDniIsRejected`, `theLastBedIsForOnePersonOnly`, `rsw_1_1_2_missingDocumentsAreListed` |
| RSW 1.1.7 Copias de seguridad periódicas | ⛔ | Es responsabilidad de la infraestructura (backups del PostgreSQL administrado), no de la aplicación | — |
| RSW 1.1.8 / 1.1.9 Edición de los datos y auditoría de cada modificación | 🟡 | `AuditService` registra ingreso, confirmación, cambios (con el detalle campo por campo) y egreso; pantalla *Auditoría*. La ficha médica se edita en pantalla; el teléfono, la habitación o la cuota se cambian por la API (`PATCH /api/residents/{id}`) y todavía no tienen pantalla | `ResidentsTest.thePersonalDataCanBeCorrectedButNotErased` |
| RSW 1.1.10 Revertir modificaciones | ✅ | La ficha médica guarda cada versión completa y se puede restaurar una anterior; restaurar crea una versión nueva, nunca reescribe el historial | `MedicalRecordTest.aNurseChangesHarmlessFieldsDirectlyAndSensitiveOnesWithApproval` |

### RU2. Modificación de información por enfermeros (solo sus residentes asignados)

| Requisito | Estado | Dónde | Test |
|---|---|---|---|
| RSW 1.2.1 Autenticación que identifica a cada enfermero | ✅ | Usuario y contraseña propios, JWT por sesión. El rol y el estado de la cuenta se leen de la base en cada pedido | `SecurityTest.rsw_2_1_1_loginAndCurrentUser` |
| RSW 1.2.2 Cada enfermero accede solo a sus residentes asignados | ✅ | `ClinicalAccess.require`: el enfermero solo lista y abre la ficha de los residentes que tiene asignados; la jefa asigna desde la ficha del residente. En los movimientos del stock, el nombre de los demás figura como reservado | `SecurityTest.rsw_1_2_2_aNurseOnlySeesTheResidentsAssignedToThem`, `InventoryOrdersTest.onlyWhoCaresForAResidentSeesWhichMedicineTheyTook` |
| RSW 1.2.3 Interfaz con los campos necesarios | ✅ | Editor de la ficha médica y registros de cuidado (signos vitales con rangos válidos) | `MedicalRecordTest.careNotesValidateVitalSigns` |
| RSW 1.2.4 Control de versiones y reversión | ✅ | Tabla `medical_record_version` con una foto completa por versión | ver RSW 1.1.10 |
| RSW 1.2.5 Avisar a la jefa y al gerente de cambios importantes | ✅ | Notificación a gerencia y jefatura cuando cambian datos sensibles | `MedicalRecordTest` (avisos de aprobación) |
| RSW 1.2.6 Base centralizada | ✅ | Una sola base para todas las áreas | — |
| RSW 1.2.7 Cambios sensibles (medicación) requieren validación | ✅ | Si un enfermero cambia grupo sanguíneo, diagnósticos, alergias o medicación, ese cambio queda *pendiente* y el resto se guarda; la jefa o el gerente lo aprueban o rechazan | `aNurseChangesHarmlessFieldsDirectlyAndSensitiveOnesWithApproval` |

### RU3. Gestión de menús especiales (jefa de enfermería)

| Requisito | Estado | Dónde | Test |
|---|---|---|---|
| RSW 1.3.1 Asignar alimentación a residentes con necesidades especiales | ✅ | Pestaña *Alimentación* de cada residente (`POST /residents/{id}/diet`) | `ResidentsTest.theKitchenOnlySeesDietsNotClinicalData` |
| RSW 1.3.2 Crear y editar menús | 🟡 | La jefa define las **dietas** (restricciones, calorías) y cocina carga el **menú** de cada dieta por comida y día. En la entrevista quedó que quien conoce los platos es cocina; enfermería decide la dieta | — |
| RSW 1.3.3 Necesidades alimenticias en la base | ✅ | Tablas `diet_type`, `resident_diet`, `menu` | — |
| RSW 1.3.4 Historial de menús asignados | ✅ | Cambiar la dieta cierra la anterior con fecha; historial por residente | — |
| RSW 1.3.5 Recordatorio de asignar menús | ✅ | Aviso diario si una dieta especial no tiene menú para mañana | `AdministrationTest.dailyAlertsAreNotDuplicated` |
| RSW 1.3.6 Acceso restringido | ✅ | Permisos `diets.manage` y `menus.write` | `SecurityTest.rnf_1_6_rolesLimitWhatEachUserCanDo` |

### RU4. Visualización de menús por enfermería y cocina

| Requisito | Estado | Dónde | Test |
|---|---|---|---|
| RSW 1.4.1 Filtro por nombre, dieta o necesidades especiales | ✅ | *Cocina del día* (`GET /api/kitchen?q=&dietId=&specialOnly=`) | `theKitchenOnlySeesDietsNotClinicalData` |
| RSW 1.4.2 La lista se actualiza con cada cambio | ✅ | Se arma en cada consulta; la interfaz invalida la caché al guardar | — |
| RSW 1.4.3 Acceso limitado a cocina y personal autorizado | ✅ | Cocina ve dieta y restricciones, nunca diagnósticos ni alergias | mismo test |

### RU5. Información clínica sensible (gerente y jefa de enfermería)

| Requisito | Estado | Dónde | Test |
|---|---|---|---|
| RSW 1.5.1 Alertar al gerente de cada intento que requiere aprobación | ✅ | Notificación *Cambio clínico para aprobar* | `aNurseChangesHarmlessFieldsDirectlyAndSensitiveOnesWithApproval` |
| RSW 1.5.2 Reporte de cada modificación con aprobar o denegar | ✅ | Pantalla *Aprobaciones*: cada pedido muestra antes y después de cada campo, también cuando ya se resolvió | `aRequestIsApprovedOrRejectedButNeverBoth`, `aDecidedRequestStillShowsWhatItChanged` |
| RSW 1.5.3 Gerente y jefa modifican directamente | ✅ | Sus cambios se aplican sin aprobación (quedan versionados y auditados) | `aStaleEditIsRejectedInsteadOfOverwritingSomeoneElsesChange` |

### RU6. Reportes, estadísticas y cuentas (administración)

| Requisito | Estado | Dónde | Test |
|---|---|---|---|
| Reportes y estadísticas | ✅ | *Informes*: ocupación, ingresos y egresos, edades, medicación usada, actividad del personal, cobranzas; descarga en CSV para Excel | `ru6_reportsAndCsvExport` |
| RSW 2.1.1 Autenticación con credenciales | ✅ | | `wrongPasswordAndMissingTokenAreRejected` |
| RSW 2.1.2 Alta de usuarios con usuario, contraseña, área y correo | ✅ | *Usuarios*; el área sale del rol | `rsw_2_1_3_temporaryPasswordMustBeChanged` |
| RSW 2.1.3 Cambio y restablecimiento de contraseña | ✅ | *Mi cuenta*; administración genera una contraseña temporal, con la que solo se puede cambiarla. Una contraseña nueva cierra las sesiones abiertas | mismo test |
| RSW 1.6.4 Niveles de acceso por área | ✅ | Matriz de permisos en `Role` | `rnf_1_6_rolesLimitWhatEachUserCanDo` |
| RSW 1.6.5 Contraseñas cifradas | ✅ | BCrypt (hash con sal; no se pueden descifrar) | `rsw_1_6_5_passwordsAreStoredHashed` |
| RSW 1.6.6 Aviso de cuenta creada | 🟡 | Aviso de bienvenida dentro del sistema. La contraseña **no** se manda por mensaje: se entrega en persona y se cambia al entrar (mandarla por correo la expondría) | — |
| RSW 1.6.7 Auditoría de la gestión de cuentas | ✅ | Alta, cambios, blanqueos y segundo factor quedan auditados | — |

### RU7. "Solicitudes de transporte" (recepción)

El título habla de transporte, pero sus tres RSW describen un **chat**. Se implementó lo que dicen los RSW:

| Requisito | Estado | Dónde | Test |
|---|---|---|---|
| RSW 1.7.1 Comunicación en celular y computadora | ✅ | Interfaz adaptable; probada en 390 px de ancho | — |
| RSW 1.7.2 Aviso de mensajes nuevos | ✅ | Contador de no leídos en el menú y en cada canal | `ru7_chatChannelsFollowTheArea` |
| RSW 1.7.3 Chats grupales por área con los usuarios correspondientes | ✅ | Canales General, Enfermería, Cocina y Administración; cada usuario entra a los de su área | mismo test |

### RU8. Inventario de medicamentos (enfermería)

| Requisito | Estado | Dónde | Test |
|---|---|---|---|
| RSW 2.3.1 Lista de compras pendientes | ✅ | *Pedidos* en curso | `ru8_orderFromRequestToReception` |
| RSW 1.8.2 Marcar elementos como obtenidos o no obtenidos | ✅ | Al recibir un pedido se marca cada línea; solo lo obtenido entra al stock. Lo recibe administración o la jefatura de esa área | mismo test, `anOrderIsReceivedByItsAreaOrByAdministration` |

### RU10. "Comunicación interna entre departamentos"

El título habla de comunicación, pero sus RSW describen la **carga de inventario y pedidos** (la comunicación está en RU7). Se implementó lo que dicen los RSW:

| Requisito | Estado | Dónde | Test |
|---|---|---|---|
| RSW 1.9.1 / 1.9.2 Cargar medicamentos y alimentos con sus datos | ✅ | *Inventario*: cada área carga lo suyo (unidad, mínimo, vencimiento, detalle) | `eachAreaOnlyHandlesItsOwnStock` |
| RSW 1.9.4 Prioridad leve o urgente | ✅ | Los urgentes se marcan y se avisan como *URGENTE* | `ru8_orderFromRequestToReception` |
| RSW 2.4.4 El pedido aparece en la lista de pendientes | ✅ | | mismo test |
| RSW 1.9.5 Confirmación de cada operación | 🟡 | Confirmación explícita en las operaciones que no se deshacen (restaurar una versión, registrar un egreso); el resto muestra el resultado apenas se guarda. Pedir confirmación para todo entrena a aceptar sin leer | — |

## Requisitos no funcionales

| Requisito | Estado | Cómo |
|---|---|---|
| NF 1.1 Privacidad y acceso controlado | ✅ | Permisos por rol, enfermería solo ve a sus residentes, cocina no ve datos clínicos |
| NF 1.2 Equipos actuales sin actualizaciones costosas | ✅ | Aplicación web; un navegador alcanza |
| NF 1.3 Integración con sistemas hospitalarios externos | ⛔ | No había un sistema concreto con quién integrarse. La API REST documentada es el punto de entrada para hacerlo |
| NF 1.4 Usuarios concurrentes sin perder integridad | ✅ | Bloqueo de fila en stock, pedidos, fichas, aprobaciones, camas, dietas, turnos, cupos y cuotas; la ficha usa número de versión para no pisar cambios ajenos. Una prueba manda pedidos simultáneos a cada uno: por ejemplo, 20 usos de 10 unidades aceptan exactamente 10 (`concurrentConsumptionNeverOversells`) |
| NF 1.5 Auditoría de las acciones sobre datos médicos | ✅ | `audit_log` con quién, qué, cuándo y el detalle |
| NF 1.6 Roles de acceso | ✅ | 7 roles, permisos en `Role` (`rnf_1_6_rolesLimitWhatEachUserCanDo`) |
| NF 1.7 Spring y SQL | ✅ | Spring Boot 4 + PostgreSQL |
| NF 1.8 HTTPS | 🟡 | Lo da el hosting (el contenedor corre detrás de un proxy con TLS). En local es HTTP |
| NF 1.9 Interfaz intuitiva | ✅ | Pantalla *Hoy* con lo pendiente de cada área; tipografía Atkinson Hyperlegible pensada para lectura fácil |
| NF 1.10 Disponibilidad 99,99 % | ⛔ | Depende de la infraestructura, no del código |
| NF 1.11 Autenticación multifactor y gestión de sesiones | ✅ | Segundo factor con app de autenticación (TOTP, RFC 6238), sesiones con vencimiento que se cierran al cambiar la contraseña, y espera de 15 minutos después de cinco intentos fallidos (`TotpServiceTest`, `LoginThrottleTest`, `SecurityTest`) |

## Casos de uso del TPI 2

| Caso de uso | Estado | Pantalla |
|---|---|---|
| CUN Alojar residente | ✅ | Registrar ingreso → confirmación de gerencia → camas |
| CUN Elaborar comida diaria | ✅ | Cocina del día, Dietas y menús |
| CUN Brindar atención médica | ✅ | Ficha médica, Cuidados, Turnos |
| CUN Reabastecer medicamentos / alimentos | ✅ | Inventario y Pedidos |
| CUN Planificar actividades recreativas | ✅ | Turnos y actividades (con cupo) |
| CUN Realizar mantenimiento | ⛔ | Ningún RU del ERS lo pedía; quedó afuera |
| CUS Aprobar pedido a proveedor | ✅ | Pedidos (gerencia) |
| CUS Consultar turnos | ✅ | Turnos y actividades |
| CUS Modificar / Consultar ficha médica | ✅ | Ficha médica |
| CUS Consultar informes y estadísticas | ✅ | Informes |
| CUS Consultar sistema de finanzas | ✅ | Cuotas (ingresos y egresos para gerencia) |

## Inconsistencias del ERS original y cómo se interpretaron

El ERS se entregó así en 2024; el repositorio lo conserva sin cambios. Al implementarlo se encontraron estas inconsistencias:

1. **RU7 y RU10 tienen el título cambiado.** RU7 dice "solicitudes de transporte" y describe un chat; RU10 dice "comunicación interna" y describe carga de inventario. Se siguió el contenido de los RSW.
2. **Falta RU9.** La numeración salta de RU8 a RU10. Las cuotas (la "factura de cuota" del glosario del TPI 2 y el CUS *Consultar sistema de finanzas*) se implementaron en ese lugar.
3. **Numeración de RSW mezclada.** Dentro de RU6 aparecen RSW 2.1.x y dentro de RU8 y RU10 aparecen RSW 2.3.1 y 2.4.4. Se mantuvieron los números tal como están para que se puedan buscar en el documento.
4. **Dos fechas de entrevista.** El informe de la entrevista dice 22/05/2023 y el resto del trabajo es de 2024. Se dejó como está.
5. **RNF 1.7 dice "desarrollarse en SQL con frameworks como Spring".** SQL no es un lenguaje para la aplicación; se usó Java con Spring Boot y SQL para la base, que es lo que el requisito quería decir.
