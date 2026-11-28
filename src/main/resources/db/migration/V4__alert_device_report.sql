ALTER TABLE alerting.alerts
    ADD COLUMN leak_detected boolean,
    ADD COLUMN observed_valve_open boolean,
    ADD COLUMN autonomous_actuation_reported boolean,
    ADD COLUMN autonomous_actuation_result varchar(9)
        CHECK (autonomous_actuation_result IN ('SUCCEEDED', 'FAILED', 'UNKNOWN'));

UPDATE alerting.alerts AS alert
SET leak_detected = receipt.leak_detected,
    observed_valve_open = receipt.observed_valve_open,
    autonomous_actuation_reported = receipt.autonomous_actuation_reported,
    autonomous_actuation_result = receipt.autonomous_actuation_result
FROM alerting.telemetry_receipt AS receipt
WHERE receipt.device_id = alert.device_id AND receipt.event_id = alert.event_id;
