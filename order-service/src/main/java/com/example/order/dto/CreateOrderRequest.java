package com.example.order.dto;

import com.example.order.domain.Category;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateOrderRequest(
        @NotNull Category category,
        @NotNull @Valid CustomerRef customer,
        @NotNull @Valid SiteRef site,
        @NotNull @Size(min = 1) @Valid List<OrderItemRequest> orderItems,
        @NotNull @Valid PaymentMethodRequest paymentMethod
) {
}
