CREATE TABLE app.service_state (
    service_code varchar(3) PRIMARY KEY,
    source_id varchar(128) NOT NULL,
    physical_beds integer NOT NULL,
    opened_beds integer NOT NULL,
    occupied_beds integer NOT NULL,
    active_stay_ids text NOT NULL,
    last_sequence bigint NOT NULL,
    state_version bigint NOT NULL,
    updated_at timestamptz NOT NULL,
    last_signal_at timestamptz NOT NULL,
    CONSTRAINT ck_state_capacity CHECK (physical_beds >= 0 AND opened_beds BETWEEN 0 AND physical_beds
        AND occupied_beds BETWEEN 0 AND opened_beds),
    CONSTRAINT ck_state_sequence CHECK (last_sequence >= 1 AND state_version >= 1),
    CONSTRAINT ck_state_stays CHECK (jsonb_typeof(active_stay_ids::jsonb) = 'array'
        AND jsonb_array_length(active_stay_ids::jsonb) = occupied_beds)
);

CREATE TABLE app.applied_movement (
    event_id uuid PRIMARY KEY,
    service_code varchar(3) NOT NULL REFERENCES app.service_state(service_code),
    source_id varchar(128) NOT NULL,
    sequence bigint NOT NULL,
    event_type varchar(20) NOT NULL,
    stay_id uuid,
    occurred_at timestamptz NOT NULL,
    applied_at timestamptz NOT NULL,
    state_version bigint NOT NULL,
    event_json text NOT NULL,
    CONSTRAINT uq_movement_sequence UNIQUE (service_code, source_id, sequence),
    CONSTRAINT ck_movement_type CHECK (event_type IN ('INITIAL_STATE', 'ADMISSION', 'DISCHARGE')),
    CONSTRAINT ck_movement_json CHECK (event_json::jsonb IS NOT NULL),
    CONSTRAINT ck_movement_stay CHECK ((event_type = 'INITIAL_STATE' AND stay_id IS NULL)
        OR (event_type IN ('ADMISSION', 'DISCHARGE') AND stay_id IS NOT NULL))
);

CREATE INDEX ix_movement_history ON app.applied_movement(service_code, applied_at DESC, state_version DESC);
