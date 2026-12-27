CREATE TABLE app.quality_processing
(
    processing_id     uuid PRIMARY KEY,
    event_id          uuid,
    trace_id          uuid,
    service_code      text,
    raw_event         text,
    validated_event   text,
    status            varchar(16)  NOT NULL,
    validation_errors text         NOT NULL,
    rejection_reason  text,
    processed_at      timestamptz  NOT NULL,
    source_topic      varchar(249) NOT NULL,
    source_partition  integer      NOT NULL,
    source_offset     bigint       NOT NULL,
    source_key        text,
    kafka_timestamp   timestamptz,
    deduplicated      boolean      NOT NULL DEFAULT false,
    CONSTRAINT ck_quality_processing_status CHECK (status IN ('ACCEPTED', 'REJECTED')),
    CONSTRAINT ck_quality_processing_event_payload CHECK (
        (status = 'ACCEPTED' AND validated_event IS NOT NULL AND rejection_reason IS NULL)
        OR (status = 'REJECTED' AND validated_event IS NULL AND rejection_reason IS NOT NULL)
    ),
    CONSTRAINT ck_quality_processing_validation_errors CHECK (validation_errors::jsonb IS NOT NULL),
    CONSTRAINT uq_quality_processing_kafka_record UNIQUE (source_topic, source_partition, source_offset)
);

CREATE INDEX ix_quality_processing_event_id
    ON app.quality_processing (event_id)
    WHERE event_id IS NOT NULL;

CREATE TABLE app.quality_outbox
(
    event_id      uuid PRIMARY KEY,
    service_code  varchar(3)  NOT NULL,
    event_json    text        NOT NULL,
    created_at    timestamptz NOT NULL,
    published_at  timestamptz,
    CONSTRAINT ck_quality_outbox_event_json CHECK (event_json::jsonb IS NOT NULL)
);

CREATE INDEX ix_quality_outbox_pending
    ON app.quality_outbox (created_at, event_id)
    WHERE published_at IS NULL;
