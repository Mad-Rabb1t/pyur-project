package com.example.order.dto;

import com.example.order.domain.OrderState;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

import java.util.List;
import java.util.Optional;

public record PatchOrderRequest(
        @JsonSetter(nulls = Nulls.AS_EMPTY)
        Optional<OrderState> state,
        @JsonSetter(nulls = Nulls.AS_EMPTY)
        Optional<List<OrderItemRequest>> orderItems,
        @JsonSetter(nulls = Nulls.AS_EMPTY)
        Optional<PaymentMethodRequest> paymentMethod
) {
}
