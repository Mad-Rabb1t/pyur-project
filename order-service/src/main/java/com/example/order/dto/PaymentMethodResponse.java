package com.example.order.dto;

import com.example.order.domain.PaymentType;

public record PaymentMethodResponse(PaymentType type, String iban) {
}
