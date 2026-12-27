CREATE TABLE app.forecast (
    forecast_id uuid PRIMARY KEY,
    service_code varchar(3) NOT NULL REFERENCES app.service_state(service_code),
    as_of timestamptz NOT NULL,
    generated_at timestamptz NOT NULL,
    model_version varchar(128) NOT NULL,
    inference_run_id uuid NOT NULL,
    estimates jsonb NOT NULL,
    CONSTRAINT uq_forecast_identity UNIQUE (service_code, as_of, model_version),
    CONSTRAINT ck_forecast_estimates_array CHECK (jsonb_typeof(estimates) = 'array' AND jsonb_array_length(estimates) = 4)
);

CREATE INDEX ix_forecast_latest ON app.forecast(service_code, as_of DESC, generated_at DESC);
