package com.ventrax.alerting.notifications.infrastructure.notifications;

import com.ventrax.alerting.notifications.application.outbound.NotificationDispatchResult;
import com.ventrax.alerting.notifications.application.outbound.NotificationMessage;
import com.ventrax.alerting.notifications.application.outbound.NotificationStrategy;

public abstract class AbstractNotificationStrategy implements NotificationStrategy {

    private final String provider;
    private final NotificationAdapterRegistry adapterRegistry;
    private final ProviderCircuitBreaker circuitBreaker;

    protected AbstractNotificationStrategy(
            String provider,
            NotificationAdapterRegistry adapterRegistry,
            ProviderCircuitBreaker circuitBreaker) {
        this.provider = provider;
        this.adapterRegistry = adapterRegistry;
        this.circuitBreaker = circuitBreaker;
    }

    @Override
    public NotificationDispatchResult send(NotificationMessage message) {
        if (!circuitBreaker.allow(provider)) {
            return NotificationDispatchResult.circuitOpen();
        }
        NotificationDispatchResult result;
        try {
            result = adapterRegistry.adapterFor(channel()).send(message);
        } catch (RuntimeException failure) {
            circuitBreaker.recordFailure(provider);
            throw failure;
        }
        switch (result.outcome()) {
            case ACCEPTED, DELIVERED, PERMANENT_FAILURE -> circuitBreaker.recordSuccess(provider);
            case TRANSIENT_FAILURE, INDETERMINATE -> circuitBreaker.recordFailure(provider);
            case CIRCUIT_OPEN -> {
                // Adapters do not manage the provider circuit.
            }
        }
        return result;
    }
}
