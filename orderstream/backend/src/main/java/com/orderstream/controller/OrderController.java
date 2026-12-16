package com.orderstream.controller;

import com.orderstream.domain.OrderStatus;
import com.orderstream.dto.CheckoutRequest;
import com.orderstream.dto.OrderResponse;
import com.orderstream.dto.PlatformMetricsDto;
import com.orderstream.repository.InventoryBucketRepository;
import com.orderstream.repository.OrderRepository;
import com.orderstream.repository.OutboxEventRepository;
import com.orderstream.service.OrderCheckoutService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderCheckoutService checkoutService;
    private final OrderRepository orderRepo;
    private final OutboxEventRepository outboxRepo;
    private final InventoryBucketRepository inventoryRepo;

    public OrderController(OrderCheckoutService checkoutService,
                           OrderRepository orderRepo,
                           OutboxEventRepository outboxRepo,
                           InventoryBucketRepository inventoryRepo) {
        this.checkoutService = checkoutService;
        this.orderRepo = orderRepo;
        this.outboxRepo = outboxRepo;
        this.inventoryRepo = inventoryRepo;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> checkout(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CheckoutRequest request) {
        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? UUID.randomUUID().toString()
                : idempotencyKey;
        OrderResponse response = checkoutService.checkout(key, request);
        HttpStatus status = response.idempotentReplay() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping
    public List<OrderResponse> listRecentOrders() {
        return orderRepo.findTop100ByOrderByCreatedAtDesc().stream()
                .map(o -> OrderResponse.from(o, false))
                .toList();
    }

    @PatchMapping("/{orderId}/status")
    public OrderResponse updateStatus(@PathVariable UUID orderId, @RequestParam OrderStatus status) {
        return checkoutService.updateStatus(orderId, status);
    }

    @GetMapping("/metrics")
    public PlatformMetricsDto getMetrics() {
        return new PlatformMetricsDto(
                orderRepo.count(),
                outboxRepo.countByStatus("PENDING"),
                inventoryRepo.countNegativeStockRows(),
                0.0
        );
    }
}
