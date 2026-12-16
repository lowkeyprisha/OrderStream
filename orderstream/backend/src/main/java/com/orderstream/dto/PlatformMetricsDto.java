package com.orderstream.dto;

public record PlatformMetricsDto(
        long totalOrders,
        long pendingOutboxEvents,
        long negativeStockRows,
        double ordersPerSecond
) {}
