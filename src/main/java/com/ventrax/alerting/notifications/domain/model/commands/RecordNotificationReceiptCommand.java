package com.ventrax.alerting.notifications.domain.model.commands;

import com.ventrax.alerting.notifications.domain.model.valueobjects.DeliveryStatus;
import com.ventrax.alerting.notifications.domain.model.valueobjects.NotificationChannel;

public record RecordNotificationReceiptCommand(
        String providerMessageId,
        DeliveryStatus status,
        String errorCode,
        String errorMessage,
        NotificationChannel channel) {
    public RecordNotificationReceiptCommand(
            String providerMessageId, DeliveryStatus status, String errorCode, String errorMessage) {
        this(providerMessageId, status, errorCode, errorMessage, null);
    }


    public RecordNotificationReceiptCommand {
        if (providerMessageId == null || providerMessageId.isBlank()) {
            throw new IllegalArgumentException("notification.error.receipt.invalid");
        }
        if (status == null || status == DeliveryStatus.PENDING) {
            throw new IllegalArgumentException("notification.error.receipt.invalid");
        }
    }
}
