# Del modelo de dominio a la base de datos

El [diagrama de clases del TPI 2](tpi-2024/2-modelado/diagramas/Diagrama%20de%20clases%20(modelo%20de%20dominio).png) describe el negocio de Vitales. Un modelo de dominio no es una base de datos, así que al implementarlo algunas clases se juntaron, otras se separaron y aparecieron tablas que el negocio no nombra pero el sistema necesita (versiones, aprobaciones, auditoría). Este documento explica cada decisión.

## Correspondencia

| Clase del modelo de dominio | En el sistema | Por qué |
|---|---|---|
| Trabajador, y sus subclases Gerente, Administrativa, Recepcionista, Jefe de enfermería, Enfermero, Jefe de cocineros, Cocinero | `app_user` con un `role` | Las subclases no tienen atributos propios: solo cambian **qué puede hacer** cada uno. Eso es un rol con permisos (`Role.java`), no herencia. Agregar un rol no cambia la base |
| Conserje | — | Ningún requisito del ERS le da tareas en el sistema (el CUN *Realizar mantenimiento* quedó fuera del alcance) |
| Residente | `resident` | Se agregó el **estado** (`PENDING_REVIEW`, `ACTIVE`, `DISCHARGED`) para el RSW 1.1.3 (el gerente confirma el ingreso) y para el egreso, que el modelo no tenía |
| "Num. habitación" de Residente | `room` | La habitación pasó a ser una tabla con su cantidad de camas: así el sistema sabe si hay lugar antes de alojar (diagrama de actividades *Alojar residente*) |
| Médico de cabecera | `physician` | Igual que en el modelo |
| Turno médico de cabecera, Turno (Luis Anchorena) | `appointment` | Los dos son "fecha y hora de una visita médica a un residente"; solo cambia el médico. Una tabla con `physician_id` opcional evita duplicar la lógica (choques de horario, cierre del turno) |
| Ficha médica | `medical_record` | Con número de **versión** para detectar ediciones simultáneas |
| Hoja de ficha médica | `care_note` | Cada hoja es un registro de atención (control, tratamiento, medicación, incidente) con signos vitales |
| — | `medical_record_version` | RSW 1.1.10 y 1.2.4 piden volver a versiones anteriores: cada cambio guarda la ficha completa |
| — | `clinical_change_request` | RSW 1.2.7 y RU5: el cambio sensible de un enfermero espera aprobación. Guarda sobre qué versión se pidió para no aprobar algo pensado sobre datos viejos |
| Tipo de alimentación (fecha de inicio, fecha de fin, objetivo) | `diet_type` + `resident_diet` | El modelo mezcla dos cosas: **qué es** una dieta (nombre, restricciones, calorías) y **a quién se le asignó y cuándo** (inicio, fin, objetivo). Separarlas permite el historial del RSW 1.3.4 |
| — | `menu` | RU3 y RU4 hablan de menús; el modelo no los tenía. Un menú es lo que se sirve a una dieta en una comida de un día |
| Medicamento, Alimento, Inventario de medicamentos, Inventario de alimentos disponibles | `inventory_item` con `kind` | Medicamento e inventario de medicamentos tienen la misma forma que sus pares de alimentos (nombre, cantidad, vencimiento). Una tabla con el tipo evita duplicar todo; los permisos separan quién maneja cada uno |
| — | `inventory_movement` | Cada uso o ingreso de stock queda registrado (a qué residente se le dio, quién) para los informes de medicación |
| Pedido de medicamentos, Pedido de alimentos | `purchase_order` con `kind` | Mismo motivo. Se agregó el **estado** del pedido (pedido, para aprobar, aprobado, enviado, recibido) para seguir el CUS *Aprobar pedido a proveedor* |
| Línea de pedido de medicamentos / de alimentos | `purchase_order_line` | Con `obtained` para el RSW 1.8.2 (marcar obtenido o no obtenido) |
| Proveedor, Proveedor de medicamentos, Proveedor de alimentos | `supplier` con `kind` | Las subclases no agregan atributos |
| Factura de cuota | `fee_invoice` | Una por residente y mes (`UNIQUE`), así no se cobra dos veces |
| Agenda, Actividad recreativa | `activity` + `activity_enrollment` | La agenda es la lista de actividades; la inscripción tiene cupo |
| Informes y estadísticas | — | No se guardan: se calculan en el momento con los datos reales (`ReportController`) |
| Vitales | — | Hay una sola empresa; no hace falta una tabla |
| — | `audit_log`, `notification`, `chat_message`, `waitlist_entry`, `nurse_assignment` | Auditoría (NF 1.5), avisos (RSW 1.2.5, 1.3.5, 1.5.1), chat (RU7), lista de espera (cuando no hay camas) y la asignación de enfermeros que pide el RSW 1.2.2 ("residentes asignados") |

## Diagrama de la base

```mermaid
erDiagram
    room ||--o{ resident : aloja
    physician ||--o{ resident : "médico de cabecera"
    resident ||--|| medical_record : tiene
    medical_record ||--|{ medical_record_version : versiones
    medical_record ||--o{ clinical_change_request : "cambios para aprobar"
    medical_record ||--o{ care_note : "hojas de atención"
    resident ||--o{ resident_diet : alimentación
    diet_type ||--o{ resident_diet : ""
    diet_type ||--o{ menu : menús
    resident ||--o{ nurse_assignment : "a cargo de"
    app_user ||--o{ nurse_assignment : ""
    resident ||--o{ appointment : turnos
    physician ||--o{ appointment : ""
    activity ||--o{ activity_enrollment : inscriptos
    resident ||--o{ activity_enrollment : ""
    resident ||--o{ fee_invoice : cuotas
    inventory_item ||--o{ inventory_movement : movimientos
    purchase_order ||--|{ purchase_order_line : líneas
    inventory_item ||--o{ purchase_order_line : ""
    supplier ||--o{ purchase_order : provee
    app_user ||--o{ audit_log : "hizo"
    app_user ||--o{ chat_message : escribió

    resident {
        bigint id
        text dni UK
        text status "PENDING_REVIEW, ACTIVE, DISCHARGED"
        date admitted_on
        numeric monthly_fee
    }
    medical_record {
        bigint id
        int version "control de edición simultánea"
        text blood_type "sensible"
        text diagnoses "sensible"
        text allergies "sensible"
        jsonb medications "sensible"
    }
    clinical_change_request {
        bigint id
        int base_version
        jsonb proposed
        text status "PENDING, APPROVED, REJECTED"
    }
    inventory_item {
        bigint id
        text kind "MEDICATION, FOOD"
        int quantity "CHECK >= 0"
        int min_quantity
        date expires_on
    }
    purchase_order {
        bigint id
        text kind
        text priority "LOW, URGENT"
        text status
    }
    fee_invoice {
        bigint id
        date period "UNIQUE con resident_id"
        text status "PENDING, PAID"
    }
```

## Concurrencia

El ERS pide (NF 1.4) que varios usuarios trabajen a la vez sin romper los datos. Los lugares donde dos personas pueden chocar:

- **Camas:** recepción y gerencia alojan a dos personas en la última cama. Se bloquea la fila de la habitación antes de contar las ocupadas: entra una y la otra recibe la sugerencia de la lista de espera.
- **Stock:** dos enfermeros usan las últimas unidades al mismo tiempo. Se bloquea la fila del artículo (`SELECT … FOR UPDATE`) y la base además rechaza cantidades negativas. El test `concurrentConsumptionNeverOversells` lanza 20 usos simultáneos sobre 10 unidades: se aceptan exactamente 10.
- **Ficha médica:** la jefa y un enfermero editan a la vez. Cada edición dice sobre qué versión se hizo; si la ficha cambió mientras tanto, la segunda se rechaza con un mensaje para recargar, en lugar de pisar el cambio del otro.
- **Aprobaciones:** si la ficha cambió después de que se pidió un cambio sensible, aprobarlo aplicaría algo pensado sobre datos viejos, así que se rechaza. El pedido también se bloquea: si la jefa aprueba y la gerencia rechaza al mismo tiempo, vale lo primero que llegó.
- **Dieta, turnos y egreso de un residente:** se bloquea la fila del residente. Así queda una sola dieta actual y no hay dos turnos a la misma hora. El egreso cancela los turnos que faltan y libera los lugares en actividades.
- **Pedidos, cupos de actividades y cobro de cuotas:** bloqueo de fila; cobrar dos veces la misma cuota devuelve 409.
- **Cuotas del mes, chat y avisos:** se crean la primera vez que alguien los abre. Se insertan con `ON CONFLICT`, así que dos personas pueden abrirlos a la vez.
