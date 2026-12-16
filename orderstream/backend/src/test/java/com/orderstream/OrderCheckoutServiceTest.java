package com.orderstream;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderstream.domain.InventoryBucket;
import com.orderstream.domain.ProductDocument;
import com.orderstream.dto.CheckoutRequest;
import com.orderstream.dto.OrderResponse;
import com.orderstream.repository.*;
import com.orderstream.service.OrderCheckoutService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OrderCheckoutServiceTest {

    private InventoryBucketRepository inventoryRepo;
    private OrderRepository orderRepo;
    private IdempotencyKeyRepository idempotencyRepo;
    private OutboxEventRepository outboxRepo;
    private ProductCatalogueRepository productRepo;
    private SimpMessagingTemplate messagingTemplate;
    private OrderCheckoutService service;

    @BeforeEach
    void setup() {
        inventoryRepo = mock(InventoryBucketRepository.class);
        orderRepo = mock(OrderRepository.class);
        idempotencyRepo = mock(IdempotencyKeyRepository.class);
        outboxRepo = mock(OutboxEventRepository.class);
        productRepo = mock(ProductCatalogueRepository.class);
        messagingTemplate = mock(SimpMessagingTemplate.class);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        service = new OrderCheckoutService(
                inventoryRepo, orderRepo, idempotencyRepo, outboxRepo,
                productRepo, messagingTemplate, mapper, new SimpleMeterRegistry()
        );
    }

    @Test
    void reservesAcrossStripedBucketsAndWritesOutboxEvent() {
        var product = new ProductDocument("GPU-RTX-5090", "RTX 5090", "Electronics", "GPU",
                new BigDecimal("1999.00"), List.of("gpu"), Map.of());
        when(idempotencyRepo.findById("idem-1")).thenReturn(Optional.empty());
        when(productRepo.findBySku("GPU-RTX-5090")).thenReturn(Optional.of(product));
        when(inventoryRepo.findAvailableBucketsForUpdateSkipLocked("GPU-RTX-5090"))
                .thenReturn(List.of(new InventoryBucket("GPU-RTX-5090", 0, 2), new InventoryBucket("GPU-RTX-5090", 1, 5)));

        OrderResponse res = service.checkout("idem-1", new CheckoutRequest("cust-1", "GPU-RTX-5090", 4));

        assertEquals(4, res.quantity());
        assertEquals(new BigDecimal("7996.00"), res.totalAmount());
        assertFalse(res.idempotentReplay());
        verify(outboxRepo, times(1)).save(any());
        verify(idempotencyRepo, times(1)).save(any());
    }

    @Test
    void preventsOversellingWhenUnlockedStockInsufficient() {
        var product = new ProductDocument("GPU-RTX-5090", "RTX 5090", "Electronics", "GPU",
                new BigDecimal("1999.00"), List.of("gpu"), Map.of());
        when(idempotencyRepo.findById("idem-2")).thenReturn(Optional.empty());
        when(productRepo.findBySku("GPU-RTX-5090")).thenReturn(Optional.of(product));
        when(inventoryRepo.findAvailableBucketsForUpdateSkipLocked("GPU-RTX-5090"))
                .thenReturn(List.of(new InventoryBucket("GPU-RTX-5090", 0, 1)));

        assertThrows(ResponseStatusException.class,
                () -> service.checkout("idem-2", new CheckoutRequest("cust-2", "GPU-RTX-5090", 5)));
        verify(orderRepo, never()).save(any());
    }
}
