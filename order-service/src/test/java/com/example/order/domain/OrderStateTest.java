package com.example.order.domain;

import com.example.order.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStateTest {

    private static final Map<OrderState, Set<OrderState>> VALID = Map.of(
            OrderState.DRAFT, Set.of(OrderState.PREVIEW),
            OrderState.PREVIEW, Set.of(OrderState.DRAFT, OrderState.SUBMITTED),
            OrderState.SUBMITTED, Set.of(OrderState.CONFIRMED),
            OrderState.CONFIRMED, Set.of()
    );

    @Test
    void coversEveryTransitionCombination() {
        for (OrderState current : OrderState.values()) {
            for (OrderState next : OrderState.values()) {
                if (VALID.get(current).contains(next)) {
                    assertThatCode(() -> current.validateTransitionTo(next)).doesNotThrowAnyException();
                } else {
                    assertThatThrownBy(() -> current.validateTransitionTo(next))
                            .isInstanceOf(InvalidStateTransitionException.class);
                }
            }
        }
    }
}
