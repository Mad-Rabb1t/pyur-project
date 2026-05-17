package com.example.order.domain;

import com.example.order.exception.InvalidStateTransitionException;

import java.util.Map;
import java.util.Set;

public enum OrderState {
    DRAFT, PREVIEW, SUBMITTED, CONFIRMED;

    private static final Map<OrderState, Set<OrderState>> ALLOWED = Map.of(
            DRAFT, Set.of(PREVIEW),
            PREVIEW, Set.of(DRAFT, SUBMITTED),
            SUBMITTED, Set.of(CONFIRMED),
            CONFIRMED, Set.of()
    );

    public void validateTransitionTo(OrderState next) {
        if (!ALLOWED.get(this).contains(next)) {
            throw new InvalidStateTransitionException(this, next);
        }
    }
}
