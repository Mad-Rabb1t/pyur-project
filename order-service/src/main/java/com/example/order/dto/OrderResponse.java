package com.example.order.dto;

import com.example.order.domain.Category;
import com.example.order.domain.OrderState;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        OrderState state,
        Category category,
        CustomerRef customer,
        SiteRef site,
        List<OrderItemResponse> orderItems,
        PaymentMethodResponse paymentMethod,
        Instant createdAt,
        Instant updatedAt
) {
}
