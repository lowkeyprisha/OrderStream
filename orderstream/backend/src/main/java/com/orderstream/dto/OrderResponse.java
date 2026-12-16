package com.orderstream.dto;

import com.orderstream.domain.OrderEntity;
import com.orderstream.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        String idempotencyKey,
        String customerId,
        String sku,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal totalAmount,
        OrderStatus status,
        Instant createdAt,
        Instant updatedAt,
        boolean idempotentReplay
) {
    public static OrderResponse from(OrderEntity e, boolean replay) {
        return new OrderResponse(
                e.getId(), e.getIdempotencyKey(), e.getCustomerId(),
                e.getSku(), e.getQuantity(), e.getUnitPrice(), e.getTotalAmount(),
                e.getStatus(), e.getCreatedAt(), e.getUpdatedAt(), replay
        );
    }
}
