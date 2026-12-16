package com.orderstream.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderstream.domain.OrderStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class OrderEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);

    private final OrderCheckoutService checkoutService;
    private final ObjectMapper objectMapper;

    public OrderEventConsumer(OrderCheckoutService checkoutService, ObjectMapper objectMapper) {
        this.checkoutService = checkoutService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${orderstream.kafka.order-events-topic}", groupId = "orderstream-fulfillment-group")
    public void onOrderEvent(String payload) {
        try {
            JsonNode node = objectMapper.readTree(payload);
            UUID orderId = UUID.fromString(node.get("orderId").asText());
            String status = node.get("status").asText();

            if ("RESERVED".equals(status)) {
                checkoutService.updateStatus(orderId, OrderStatus.CONFIRMED);
                log.debug("Confirmed order {} via Kafka event pipeline", orderId);
            }
        } catch (Exception e) {
            log.error("Error processing Kafka order event: {}", e.getMessage());
        }
    }
}
