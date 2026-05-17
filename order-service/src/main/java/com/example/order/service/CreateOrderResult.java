package com.example.order.service;

import com.example.order.dto.OrderResponse;

public record CreateOrderResult(OrderResponse order, boolean replayed) {
}
