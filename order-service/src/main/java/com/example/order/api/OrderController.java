package com.example.order.api;

import com.example.order.domain.Category;
import com.example.order.api.support.PatchOrderRequestReader;
import com.example.order.api.support.RequestBodyHasher;
import com.example.order.dto.CreateOrderRequest;
import com.example.order.dto.OrderResponse;
import com.example.order.dto.PagedResponse;
import com.example.order.service.OrderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.util.UUID;

@RestController
@Validated
@RequestMapping("/customer-orders")
public class OrderController {

    private static final Logger log = LoggerFactory.getLogger(OrderController.class);

    private final OrderService service;
    private final RequestBodyHasher requestBodyHasher;
    private final PatchOrderRequestReader patchOrderRequestReader;

    public OrderController(
            OrderService service,
            RequestBodyHasher requestBodyHasher,
            PatchOrderRequestReader patchOrderRequestReader) {
        this.service = service;
        this.requestBodyHasher = requestBodyHasher;
        this.patchOrderRequestReader = patchOrderRequestReader;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(
            @RequestBody @Valid CreateOrderRequest requestBody,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        log.info("Received create order request category={} itemCount={} idempotencyKeyPresent={}",
                requestBody.category(), requestBody.orderItems().size(), idempotencyKey != null && !idempotencyKey.isBlank());
        var result = service.create(requestBody, idempotencyKey, requestBodyHasher.sha256(request));
        ResponseEntity.BodyBuilder builder = ResponseEntity.created(URI.create("/customer-orders/" + result.order().id()));
        if (result.replayed()) {
            builder.header("Idempotency-Replayed", "true");
        }
        return builder.body(result.order());
    }

    @GetMapping("/{id}")
    public OrderResponse findById(@PathVariable UUID id) {
        log.info("Received find order request orderId={}", id);
        return service.findById(id);
    }

    @GetMapping
    public PagedResponse<OrderResponse> list(
            @RequestParam(defaultValue = "20") @Min(0) int limit,
            @RequestParam(defaultValue = "0") @Min(0) int offset,
            @RequestParam(required = false) Category category) {
        log.info("Received list orders request category={} limit={} offset={}", category, limit, offset);
        return service.list(category, limit, offset);
    }

    @PatchMapping(
            path = "/{id}",
            consumes = {MediaType.APPLICATION_JSON_VALUE, "application/merge-patch+json"}
    )
    public OrderResponse patch(@PathVariable UUID id, @RequestBody String requestBody) {
        log.info("Received patch order request orderId={}", id);
        return service.patch(id, patchOrderRequestReader.read(requestBody));
    }
}
