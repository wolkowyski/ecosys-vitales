-- EcoSys Vitales: initial schema.
-- Based on the domain model of TPI 2 (2024), see docs/modelo.md for what changed and why.

-- ---------------------------------------------------------------- users and audit
CREATE TABLE app_user (
    id                  BIGSERIAL PRIMARY KEY,
    username            VARCHAR(50)  NOT NULL UNIQUE,
    full_name           VARCHAR(120) NOT NULL,
    email               VARCHAR(120),
    area                VARCHAR(30)  NOT NULL,              -- RSW 2.1.2: área del usuario
    role                VARCHAR(30)  NOT NULL,
    password_hash       VARCHAR(255) NOT NULL,
    active              BOOLEAN      NOT NULL DEFAULT TRUE,
    must_change_password BOOLEAN     NOT NULL DEFAULT FALSE,
    totp_secret         VARCHAR(64),                        -- RNF 1.11: second factor (TOTP)
    totp_enabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE audit_log (
    id          BIGSERIAL PRIMARY KEY,
    at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    user_id     BIGINT REFERENCES app_user (id),
    action      VARCHAR(40) NOT NULL,
    entity      VARCHAR(40) NOT NULL,
    entity_id   BIGINT,
    detail      JSONB
);
CREATE INDEX ix_audit_entity ON audit_log (entity, entity_id);
CREATE INDEX ix_audit_at ON audit_log (at DESC);

-- ---------------------------------------------------------------- residents
CREATE TABLE room (
    id      BIGSERIAL PRIMARY KEY,
    number  VARCHAR(10) NOT NULL UNIQUE,
    floor   INT         NOT NULL,
    beds    INT         NOT NULL CHECK (beds > 0)
);

CREATE TABLE physician (                                    -- médico de cabecera
    id          BIGSERIAL PRIMARY KEY,
    full_name   VARCHAR(120) NOT NULL,
    specialty   VARCHAR(80),
    phone       VARCHAR(30)
);

CREATE TABLE resident (
    id                  BIGSERIAL PRIMARY KEY,
    first_name          VARCHAR(60)  NOT NULL,
    last_name           VARCHAR(60)  NOT NULL,
    dni                 VARCHAR(12)  NOT NULL UNIQUE,       -- RSW 1.1.6: sin duplicados
    birth_date          DATE         NOT NULL,
    phone               VARCHAR(30),
    address             VARCHAR(160),
    emergency_contact   VARCHAR(120) NOT NULL,
    emergency_phone     VARCHAR(30)  NOT NULL,
    room_id             BIGINT REFERENCES room (id),
    physician_id        BIGINT REFERENCES physician (id),
    admitted_on         DATE         NOT NULL,
    status              VARCHAR(20)  NOT NULL,              -- PENDING_REVIEW, ACTIVE, DISCHARGED
    monthly_fee         NUMERIC(12, 2) NOT NULL,
    confirmed_by        BIGINT REFERENCES app_user (id),    -- RSW 1.1.3: revisión del gerente
    confirmed_at        TIMESTAMPTZ,
    discharged_on       DATE,
    discharge_reason    VARCHAR(200),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE waitlist_entry (                               -- CUN Alojar residente, camino 2.1 a 2.3
    id          BIGSERIAL PRIMARY KEY,
    full_name   VARCHAR(120) NOT NULL,
    contact     VARCHAR(120),
    notes       VARCHAR(300),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    notified_at TIMESTAMPTZ
);

CREATE TABLE nurse_assignment (                             -- CUS Asignar enfermero, RSW 1.2.2
    id          BIGSERIAL PRIMARY KEY,
    nurse_id    BIGINT NOT NULL REFERENCES app_user (id),
    resident_id BIGINT NOT NULL REFERENCES resident (id),
    since       DATE   NOT NULL,
    UNIQUE (nurse_id, resident_id)
);

-- ---------------------------------------------------------------- medical record
CREATE TABLE medical_record (                               -- ficha médica
    id              BIGSERIAL PRIMARY KEY,
    resident_id     BIGINT NOT NULL UNIQUE REFERENCES resident (id),
    version         INT    NOT NULL DEFAULT 1,             -- also used for optimistic locking
    blood_type      VARCHAR(5),
    diagnoses       TEXT,
    allergies       TEXT,
    mobility        VARCHAR(60),
    clinical_summary TEXT,
    observations    TEXT,
    medications     JSONB  NOT NULL DEFAULT '[]',           -- [{name, dose, schedule}]
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by      BIGINT REFERENCES app_user (id)
);

CREATE TABLE medical_record_version (                       -- RSW 1.1.10 / 1.2.4: versiones y reversión
    id          BIGSERIAL PRIMARY KEY,
    record_id   BIGINT NOT NULL REFERENCES medical_record (id),
    version     INT    NOT NULL,
    snapshot    JSONB  NOT NULL,
    changed_by  BIGINT REFERENCES app_user (id),
    changed_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    reason      VARCHAR(200),
    UNIQUE (record_id, version)
);

CREATE TABLE clinical_change_request (                      -- RSW 1.2.7 / RU5: cambios sensibles con aprobación
    id              BIGSERIAL PRIMARY KEY,
    record_id       BIGINT NOT NULL REFERENCES medical_record (id),
    base_version    INT    NOT NULL,
    proposed        JSONB  NOT NULL,
    reason          VARCHAR(300) NOT NULL,
    status          VARCHAR(20) NOT NULL,                   -- PENDING, APPROVED, REJECTED
    requested_by    BIGINT NOT NULL REFERENCES app_user (id),
    requested_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    decided_by      BIGINT REFERENCES app_user (id),
    decided_at      TIMESTAMPTZ,
    decision_note   VARCHAR(300)
);

CREATE TABLE care_note (                                    -- hoja de ficha médica
    id              BIGSERIAL PRIMARY KEY,
    record_id       BIGINT NOT NULL REFERENCES medical_record (id),
    at              TIMESTAMPTZ NOT NULL,
    kind            VARCHAR(30) NOT NULL,                   -- CONTROL, TREATMENT, MEDICATION, INCIDENT
    description     TEXT NOT NULL,
    systolic        INT,
    diastolic       INT,
    heart_rate      INT,
    temperature     NUMERIC(4, 1),
    author_id       BIGINT NOT NULL REFERENCES app_user (id)
);
CREATE INDEX ix_care_note_record ON care_note (record_id, at DESC);

-- ---------------------------------------------------------------- nutrition
CREATE TABLE diet_type (                                    -- tipo de alimentación
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(80) NOT NULL UNIQUE,
    description     TEXT,
    restrictions    VARCHAR(300),
    daily_calories  INT,
    special         BOOLEAN NOT NULL DEFAULT FALSE          -- necesidades especiales (RU3)
);

CREATE TABLE resident_diet (                                -- historial de dietas asignadas (RSW 1.3.4)
    id          BIGSERIAL PRIMARY KEY,
    resident_id BIGINT NOT NULL REFERENCES resident (id),
    diet_id     BIGINT NOT NULL REFERENCES diet_type (id),
    start_date  DATE   NOT NULL,
    end_date    DATE,
    objective   VARCHAR(200),
    assigned_by BIGINT REFERENCES app_user (id)
);
CREATE INDEX ix_resident_diet ON resident_diet (resident_id, start_date DESC);

CREATE TABLE menu (                                         -- menú por tipo de alimentación y comida
    id          BIGSERIAL PRIMARY KEY,
    diet_id     BIGINT NOT NULL REFERENCES diet_type (id),
    day         DATE   NOT NULL,
    meal        VARCHAR(20) NOT NULL,                       -- BREAKFAST, LUNCH, SNACK, DINNER
    dishes      VARCHAR(300) NOT NULL,
    notes       VARCHAR(300),
    UNIQUE (diet_id, day, meal)
);

-- ---------------------------------------------------------------- inventory and orders
CREATE TABLE supplier (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    kind        VARCHAR(20)  NOT NULL,                      -- MEDICATION, FOOD
    phone       VARCHAR(30),
    email       VARCHAR(120),
    address     VARCHAR(160)
);

CREATE TABLE inventory_item (
    id              BIGSERIAL PRIMARY KEY,
    kind            VARCHAR(20)  NOT NULL,                  -- MEDICATION, FOOD
    name            VARCHAR(120) NOT NULL,
    unit            VARCHAR(30)  NOT NULL,
    quantity        INT          NOT NULL DEFAULT 0 CHECK (quantity >= 0),
    min_quantity    INT          NOT NULL DEFAULT 0,
    expires_on      DATE,
    details         VARCHAR(200),                           -- dosis, proteínas, etc.
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (kind, name)
);

CREATE TABLE inventory_movement (
    id          BIGSERIAL PRIMARY KEY,
    item_id     BIGINT NOT NULL REFERENCES inventory_item (id),
    at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    quantity    INT    NOT NULL,                            -- signed
    reason      VARCHAR(30) NOT NULL,                       -- CONSUMPTION, RECEIVED, ADJUSTMENT, NEW_ITEM
    resident_id BIGINT REFERENCES resident (id),            -- a quién se le suministró
    user_id     BIGINT NOT NULL REFERENCES app_user (id),
    notes       VARCHAR(200)
);
CREATE INDEX ix_movement_item ON inventory_movement (item_id, at DESC);

CREATE TABLE purchase_order (                               -- pedido de medicamentos / alimentos
    id              BIGSERIAL PRIMARY KEY,
    kind            VARCHAR(20) NOT NULL,
    supplier_id     BIGINT REFERENCES supplier (id),
    priority        VARCHAR(10) NOT NULL,                   -- RSW 1.9.4: LOW (leve), URGENT (urgente)
    status          VARCHAR(20) NOT NULL,                   -- REQUESTED, PENDING_APPROVAL, APPROVED, REJECTED, SENT, RECEIVED
    notes           VARCHAR(300),
    requested_by    BIGINT NOT NULL REFERENCES app_user (id),
    requested_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    decided_by      BIGINT REFERENCES app_user (id),
    decided_at      TIMESTAMPTZ,
    decision_note   VARCHAR(300),
    received_at     TIMESTAMPTZ
);

CREATE TABLE purchase_order_line (
    id          BIGSERIAL PRIMARY KEY,
    order_id    BIGINT NOT NULL REFERENCES purchase_order (id) ON DELETE CASCADE,
    item_id     BIGINT NOT NULL REFERENCES inventory_item (id),
    quantity    INT    NOT NULL CHECK (quantity > 0),
    unit_price  NUMERIC(12, 2),
    obtained    BOOLEAN                                     -- RSW 1.8.2: obtenido / no obtenido (null = sin marcar)
);

-- ---------------------------------------------------------------- agenda
CREATE TABLE appointment (                                  -- turno médico
    id              BIGSERIAL PRIMARY KEY,
    resident_id     BIGINT NOT NULL REFERENCES resident (id),
    physician_id    BIGINT REFERENCES physician (id),       -- null: lo atiende el Dr. Anchorena (gerente)
    starts_at       TIMESTAMPTZ NOT NULL,
    reason          VARCHAR(200) NOT NULL,
    status          VARCHAR(20) NOT NULL,                   -- SCHEDULED, DONE, CANCELLED
    notes           VARCHAR(300),
    created_by      BIGINT NOT NULL REFERENCES app_user (id)
);
CREATE INDEX ix_appointment_starts ON appointment (starts_at);

CREATE TABLE activity (                                     -- actividad recreativa
    id          BIGSERIAL PRIMARY KEY,
    title       VARCHAR(120) NOT NULL,
    description VARCHAR(300),
    starts_at   TIMESTAMPTZ  NOT NULL,
    place       VARCHAR(80)  NOT NULL,
    capacity    INT          NOT NULL CHECK (capacity > 0),
    created_by  BIGINT NOT NULL REFERENCES app_user (id)
);

CREATE TABLE activity_enrollment (
    activity_id BIGINT NOT NULL REFERENCES activity (id) ON DELETE CASCADE,
    resident_id BIGINT NOT NULL REFERENCES resident (id),
    PRIMARY KEY (activity_id, resident_id)
);

-- ---------------------------------------------------------------- billing
CREATE TABLE fee_invoice (                                  -- factura de cuota
    id          BIGSERIAL PRIMARY KEY,
    resident_id BIGINT NOT NULL REFERENCES resident (id),
    period      DATE   NOT NULL,                            -- first day of the month
    amount      NUMERIC(12, 2) NOT NULL,
    status      VARCHAR(20) NOT NULL,                       -- PENDING, PAID
    paid_at     TIMESTAMPTZ,
    method      VARCHAR(20),
    received_by BIGINT REFERENCES app_user (id),
    UNIQUE (resident_id, period)
);

-- ---------------------------------------------------------------- communication
CREATE TABLE chat_message (                                 -- RU7: chats por área
    id          BIGSERIAL PRIMARY KEY,
    channel     VARCHAR(30) NOT NULL,                       -- GENERAL, NURSING, KITCHEN, ADMINISTRATION
    author_id   BIGINT NOT NULL REFERENCES app_user (id),
    body        TEXT   NOT NULL,
    sent_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_chat_channel ON chat_message (channel, sent_at DESC);

CREATE TABLE chat_read (
    user_id         BIGINT NOT NULL REFERENCES app_user (id),
    channel         VARCHAR(30) NOT NULL,
    last_read_id    BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, channel)
);

CREATE TABLE notification (
    id          BIGSERIAL PRIMARY KEY,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    user_id     BIGINT REFERENCES app_user (id),            -- for one user...
    role        VARCHAR(30),                                -- ...or for every user with a role
    kind        VARCHAR(40) NOT NULL,
    title       VARCHAR(200) NOT NULL,
    body        TEXT,
    link        VARCHAR(120),
    dedupe_key  VARCHAR(120) UNIQUE
);

CREATE TABLE notification_read (
    notification_id BIGINT NOT NULL REFERENCES notification (id) ON DELETE CASCADE,
    user_id         BIGINT NOT NULL REFERENCES app_user (id),
    PRIMARY KEY (notification_id, user_id)
);
CREATE INDEX ix_notification_created ON notification (created_at DESC);
