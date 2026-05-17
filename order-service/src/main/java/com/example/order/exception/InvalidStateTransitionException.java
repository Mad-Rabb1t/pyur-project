package com.example.order.exception;

import com.example.order.domain.OrderState;

public class InvalidStateTransitionException extends RuntimeException {
    public InvalidStateTransitionException(OrderState current, OrderState next) {
        super("Cannot transition from " + current + " to " + next);
    }
}
