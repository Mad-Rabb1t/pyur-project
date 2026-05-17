package com.example.order.exception;

import com.example.order.domain.OrderState;

import java.util.UUID;

public class OrderNotEditableException extends RuntimeException {
    public OrderNotEditableException(UUID id, OrderState state) {
        super("Order " + id + " is in state " + state + " and cannot be modified");
    }

    public OrderNotEditableException(String message) {
        super(message);
    }
}
