package com.orderstream.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderstream.domain.*;
import com.orderstream.dto.CheckoutRequest;
import com.orderstream.dto.InventorySummaryDto;
import com.orderstream.dto.OrderResponse;
import com.orderstream.repository.*;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderCheckoutService {

    private final InventoryBucketRepository inventoryRepo;
    private final OrderRepository orderRepo;
    private final IdempotencyKeyRepository idempotencyRepo;
    private final OutboxEventRepository outboxRepo;
    private final ProductCatalogueRepository productRepo;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;
    private final Counter ordersCreatedCounter;
    private final Counter oversellPreventedCounter;

    public OrderCheckoutService(InventoryBucketRepository inventoryRepo,
                                OrderRepository orderRepo,
                                IdempotencyKeyRepository idempotencyRepo,
                                OutboxEventRepository outboxRepo,
                                ProductCatalogueRepository productRepo,
                                SimpMessagingTemplate messagingTemplate,
                                ObjectMapper objectMapper,
                                MeterRegistry meterRegistry) {
        this.inventoryRepo = inventoryRepo;
        this.orderRepo = orderRepo;
        this.idempotencyRepo = idempotencyRepo;
        this.outboxRepo = outboxRepo;
        this.productRepo = productRepo;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
        this.ordersCreatedCounter = meterRegistry.counter("orderstream.orders.created");
        this.oversellPreventedCounter = meterRegistry.counter("orderstream.oversell.prevented");
    }

    @Transactional
    public OrderResponse checkout(String idempotencyKey, CheckoutRequest req) {
        String requestHash = sha256(req.customerId() + ":" + req.sku() + ":" + req.quantity());

        // 1. Idempotency check
        var existingKey = idempotencyRepo.findById(idempotencyKey);
        if (existingKey.isPresent()) {
            IdempotencyKeyEntity saved = existingKey.get();
            if (!saved.getRequestHash().equals(requestHash)) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Idempotency-Key reused with different request payload");
            }
            try {
                OrderResponse cached = objectMapper.readValue(saved.getResponseBody(), OrderResponse.class);
                return new OrderResponse(
                        cached.id(), cached.idempotencyKey(), cached.customerId(),
                        cached.sku(), cached.quantity(), cached.unitPrice(), cached.totalAmount(),
                        cached.status(), cached.createdAt(), cached.updatedAt(), true
                );
            } catch (Exception e) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to deserialize cached response");
            }
        }

        // 2. Fetch product pricing from MongoDB catalogue
        ProductDocument product = productRepo.findBySku(req.sku())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown SKU: " + req.sku()));

        // 3. Reserve stock via PostgreSQL FOR UPDATE SKIP LOCKED across striped buckets
        List<InventoryBucket> lockedBuckets = inventoryRepo.findAvailableBucketsForUpdateSkipLocked(req.sku());
        int remainingToReserve = req.quantity();

        for (InventoryBucket bucket : lockedBuckets) {
            if (remainingToReserve == 0) break;
            int take = Math.min(bucket.getAvailableQty(), remainingToReserve);
            bucket.setAvailableQty(bucket.getAvailableQty() - take);
            bucket.setReservedQty(bucket.getReservedQty() + take);
            bucket.setUpdatedAt(Instant.now());
            remainingToReserve -= take;
        }

        if (remainingToReserve > 0) {
            oversellPreventedCounter.increment();
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Insufficient unlocked stock for SKU " + req.sku());
        }

        inventoryRepo.saveAll(lockedBuckets);

        // 4. Persist Order
        UUID orderId = UUID.randomUUID();
        OrderEntity order = new OrderEntity(
                orderId, idempotencyKey, req.customerId(), req.sku(),
                req.quantity(), product.getPrice(), OrderStatus.RESERVED
        );
        orderRepo.save(order);

        OrderResponse response = OrderResponse.from(order, false);

        // 5. Persist Transactional Outbox Event + Idempotency Record in the SAME ACID TX
        try {
            String eventPayload = objectMapper.writeValueAsString(Map.of(
                    "orderId", orderId.toString(),
                    "customerId", req.customerId(),
                    "sku", req.sku(),
                    "quantity", req.quantity(),
                    "totalAmount", order.getTotalAmount(),
                    "status", order.getStatus().name(),
                    "timestamp", Instant.now().toString()
            ));
            outboxRepo.save(new OutboxEvent("ORDER", orderId.toString(), "ORDER_RESERVED", eventPayload));

            String serializedResponse = objectMapper.writeValueAsString(response);
            idempotencyRepo.save(new IdempotencyKeyEntity(
                    idempotencyKey, requestHash, HttpStatus.CREATED.value(),
                    serializedResponse, Instant.now().plus(24, ChronoUnit.HOURS)
            ));
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize outbox/idempotency payload", e);
        }

        ordersCreatedCounter.increment();

        // 6. Push real-time update to WebSocket subscribers
        messagingTemplate.convertAndSend("/topic/orders", response);
        broadcastInventory(req.sku(), product.getName());

        return response;
    }

    @Transactional
    public OrderResponse updateStatus(UUID orderId, OrderStatus nextStatus) {
        OrderEntity order = orderRepo.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        order.setStatus(nextStatus);
        orderRepo.save(order);

        OrderResponse response = OrderResponse.from(order, false);
        messagingTemplate.convertAndSend("/topic/orders", response);
        return response;
    }

    public void broadcastInventory(String sku, String productName) {
        int avail = inventoryRepo.sumAvailableBySku(sku);
        int reserved = inventoryRepo.sumReservedBySku(sku);
        int buckets = inventoryRepo.findBySkuOrderByBucketIndexAsc(sku).size();
        messagingTemplate.convertAndSend("/topic/inventory",
                new InventorySummaryDto(sku, productName, avail, reserved, buckets));
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
