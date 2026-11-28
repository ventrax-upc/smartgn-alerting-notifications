ALTER TABLE telemetry_receipt
    ADD COLUMN measured_at timestamp with time zone,
    ADD COLUMN leak_detected boolean,
    ADD COLUMN observed_valve_open boolean,
    ADD COLUMN autonomous_actuation_reported boolean,
    ADD COLUMN autonomous_actuation_result varchar(9)
        CHECK (autonomous_actuation_result IN ('SUCCEEDED', 'FAILED', 'UNKNOWN'));
