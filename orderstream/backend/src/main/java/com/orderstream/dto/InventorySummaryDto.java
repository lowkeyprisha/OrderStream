package com.orderstream.dto;

public record InventorySummaryDto(
        String sku,
        String productName,
        int availableQty,
        int reservedQty,
        int bucketCount
) {}
