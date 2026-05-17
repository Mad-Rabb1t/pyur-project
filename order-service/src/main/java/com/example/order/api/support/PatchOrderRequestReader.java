package com.example.order.api.support;

import com.example.order.domain.OrderState;
import com.example.order.dto.OrderItemRequest;
import com.example.order.dto.PatchOrderRequest;
import com.example.order.dto.PaymentMethodRequest;
import com.example.order.exception.BadRequestException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class PatchOrderRequestReader {

    private final ObjectMapper objectMapper;

    public PatchOrderRequestReader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public PatchOrderRequest read(String requestBody) {
        try {
            JsonNode root = objectMapper.readTree(requestBody);
            if (root == null || !root.isObject()) {
                throw new BadRequestException("Malformed request body");
            }
            return new PatchOrderRequest(
                    optionalValue(root, "state", OrderState.class),
                    optionalList(root, "orderItems"),
                    optionalValue(root, "paymentMethod", PaymentMethodRequest.class)
            );
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new BadRequestException("Malformed request body");
        }
    }

    private <T> Optional<T> optionalValue(JsonNode root, String fieldName, Class<T> type) throws JsonProcessingException {
        if (!root.has(fieldName)) {
            return null;
        }
        JsonNode value = root.get(fieldName);
        return value.isNull() ? Optional.empty() : Optional.of(objectMapper.treeToValue(value, type));
    }

    private Optional<List<OrderItemRequest>> optionalList(JsonNode root, String fieldName) {
        if (!root.has(fieldName)) {
            return null;
        }
        JsonNode value = root.get(fieldName);
        return value.isNull()
                ? Optional.empty()
                : Optional.of(objectMapper.convertValue(value, new TypeReference<List<OrderItemRequest>>() {
                }));
    }
}
