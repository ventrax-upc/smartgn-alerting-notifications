package com.ventrax.alerting.notifications.infrastructure.notifications;

import java.net.URI;

final class ProviderReceiptUrls {
    private ProviderReceiptUrls() {}

    static String endpoint(String origin, String provider) {
        if (origin.isBlank()) return "";
        URI uri = URI.create(origin);
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                || (!uri.getRawPath().isEmpty() && !"/".equals(uri.getRawPath()))
                || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("PROVIDER_RECEIPTS_ORIGIN must be the Gateway HTTPS origin");
        }
        return uri.resolve("/api/v1/provider-receipts/" + provider).toString();
    }
}
