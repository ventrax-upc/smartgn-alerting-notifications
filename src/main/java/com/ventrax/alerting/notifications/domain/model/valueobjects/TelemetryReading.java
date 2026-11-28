package com.ventrax.alerting.notifications.domain.model.valueobjects;

import java.math.BigDecimal;

public record TelemetryReading(
        BigDecimal consumptionM3,
        BigDecimal pressureKpa,
        Boolean gasPresence,
        Boolean valveOpen,
        Boolean leakDetected,
        String autonomousActuationResult) {

    public TelemetryReading(BigDecimal consumptionM3, BigDecimal pressureKpa,
                            Boolean gasPresence, Boolean valveOpen) {
        this(consumptionM3, pressureKpa, gasPresence, valveOpen, null, null);
    }

    public BigDecimal valueFor(RuleMetric metric) {
        if (metric == null) return null;
        return switch (metric) {
            case CONSUMPTION -> consumptionM3;
            case PRESSURE -> pressureKpa;
            case GAS_PRESENCE -> gasPresence == null ? null : (gasPresence ? BigDecimal.ONE : BigDecimal.ZERO);
            case LEAK_DETECTED -> booleanValue(leakDetected);
            case AUTONOMOUS_ACTUATION_FAILED -> switch (autonomousActuationResult) {
                case "FAILED" -> BigDecimal.ONE;
                case "SUCCEEDED" -> BigDecimal.ZERO;
                case null, default -> null;
            };
            case VALVE_STATE -> valveOpen == null ? null : (valveOpen ? BigDecimal.ONE : BigDecimal.ZERO);
        };
    }

    private static BigDecimal booleanValue(Boolean value) {
        return value == null ? null : (value ? BigDecimal.ONE : BigDecimal.ZERO);
    }

    public boolean hasAnyMetric() {
        return consumptionM3 != null || pressureKpa != null || gasPresence != null || valveOpen != null
                || leakDetected != null || autonomousActuationResult != null;
    }
}
