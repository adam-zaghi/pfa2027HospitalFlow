CREATE TABLE app.hospital_services
(
    code          varchar(20) PRIMARY KEY,
    name          varchar(120) NOT NULL,
    physical_beds integer      NOT NULL,
    active        boolean      NOT NULL DEFAULT true,
    version       bigint       NOT NULL DEFAULT 0,
    created_at    timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_hospital_services_name_not_blank CHECK (length(trim(name)) > 0),
    CONSTRAINT ck_hospital_services_physical_beds_non_negative CHECK (physical_beds >= 0)
);

CREATE FUNCTION app.prevent_hospital_service_bed_count_change()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.physical_beds IS DISTINCT FROM OLD.physical_beds THEN
        RAISE EXCEPTION 'physical_beds is fixed after reference initialization'
            USING ERRCODE = 'check_violation',
                  CONSTRAINT = 'ck_hospital_services_physical_beds_immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_hospital_services_physical_beds_immutable
    BEFORE UPDATE OF physical_beds ON app.hospital_services
    FOR EACH ROW
    EXECUTE FUNCTION app.prevent_hospital_service_bed_count_change();

CREATE TABLE app.hospital_data_sources
(
    id                   uuid PRIMARY KEY,
    source_code          varchar(80) NOT NULL,
    hospital_service_code varchar(20) NOT NULL,
    active               boolean     NOT NULL DEFAULT true,
    created_at           timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_hospital_data_sources_source_code UNIQUE (source_code),
    CONSTRAINT fk_hospital_data_sources_hospital_service
        FOREIGN KEY (hospital_service_code)
        REFERENCES app.hospital_services (code)
        ON DELETE RESTRICT
);

CREATE INDEX ix_hospital_data_sources_hospital_service
    ON app.hospital_data_sources (hospital_service_code);

CREATE UNIQUE INDEX uq_hospital_data_sources_one_active_per_service
    ON app.hospital_data_sources (hospital_service_code)
    WHERE active = true;

CREATE TABLE app.reference_outbox
(
    sequence_id  bigint GENERATED ALWAYS AS IDENTITY NOT NULL,
    event_id     uuid PRIMARY KEY,
    event_type   varchar(80)  NOT NULL,
    service_code varchar(20)  NOT NULL,
    source_code  varchar(80),
    version      bigint       NOT NULL,
    occurred_at  timestamptz  NOT NULL,
    event_json   text         NOT NULL,
    created_at   timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at timestamptz,
    CONSTRAINT uq_reference_outbox_sequence_id UNIQUE (sequence_id),
    CONSTRAINT ck_reference_outbox_event_json CHECK (event_json::jsonb IS NOT NULL)
);

CREATE INDEX ix_reference_outbox_pending
    ON app.reference_outbox (sequence_id)
    WHERE published_at IS NULL;

INSERT INTO app.hospital_services (code, name, physical_beds)
VALUES ('MED', 'Médecine', 35),
       ('CHI', 'Chirurgie', 30),
       ('PED', 'Pédiatrie', 25);

INSERT INTO app.hospital_data_sources (id, source_code, hospital_service_code)
VALUES ('00000000-0000-0000-0000-000000000001', 'SIM-MED', 'MED'),
       ('00000000-0000-0000-0000-000000000002', 'SIM-CHI', 'CHI'),
       ('00000000-0000-0000-0000-000000000003', 'SIM-PED', 'PED');
