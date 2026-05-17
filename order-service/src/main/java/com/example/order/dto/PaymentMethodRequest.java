package com.example.order.dto;

import com.example.order.domain.PaymentType;
import jakarta.validation.constraints.NotNull;

public record PaymentMethodRequest(
        @NotNull PaymentType type,
        String iban
) {
}
