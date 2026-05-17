package com.example.order.service;

import com.example.order.catalog.CatalogClient;
import com.example.order.domain.Category;
import com.example.order.domain.Order;
import com.example.order.domain.OrderItem;
import com.example.order.domain.OrderState;
import com.example.order.domain.PaymentType;
import com.example.order.dto.CreateOrderRequest;
import com.example.order.dto.CustomerRef;
import com.example.order.dto.OrderItemRequest;
import com.example.order.dto.OrderItemResponse;
import com.example.order.dto.OrderResponse;
import com.example.order.dto.PagedResponse;
import com.example.order.dto.PatchOrderRequest;
import com.example.order.dto.PaymentMethodRequest;
import com.example.order.dto.PaymentMethodResponse;
import com.example.order.dto.SiteRef;
import com.example.order.exception.BadRequestException;
import com.example.order.exception.OrderNotEditableException;
import com.example.order.exception.OrderNotFoundException;
import com.example.order.repository.OffsetPageRequest;
import com.example.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private static final int MAX_LIMIT = 100;

    private final OrderRepository orderRepository;
    private final IdempotencyService idempotencyService;
    private final CatalogClient catalogClient;

    public OrderService(
            OrderRepository orderRepository,
            IdempotencyService idempotencyService,
            CatalogClient catalogClient) {
        this.orderRepository = orderRepository;
        this.idempotencyService = idempotencyService;
        this.catalogClient = catalogClient;
    }

    public CreateOrderResult create(CreateOrderRequest request, String idempotencyKey, String payloadHash) {
        log.info("Creating order category={} itemCount={} idempotencyKeyPresent={}",
                request.category(), request.orderItems().size(), idempotencyKey != null && !idempotencyKey.isBlank());
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = idempotencyService.resolve(idempotencyKey, payloadHash);
            if (existing.isPresent()) {
                log.info("Replaying idempotent create order request orderId={}", existing.get());
                return new CreateOrderResult(findById(existing.get()), true);
            }
        }

        validatePaymentMethod(request.paymentMethod());
        validateOfferings(request.orderItems());

        Order order = new Order(
                request.category(),
                request.customer().id(),
                request.site().id(),
                request.paymentMethod().type(),
                normalizedIban(request.paymentMethod())
        );
        order.replaceItems(toItems(request.orderItems()));
        Order saved = orderRepository.saveAndFlush(order);

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var replayed = idempotencyService.record(idempotencyKey, payloadHash, saved.getId());
            if (replayed.isPresent()) {
                log.info("Detected concurrent idempotent create replay orderId={}", replayed.get());
                return new CreateOrderResult(findById(replayed.get()), true);
            }
        }

        log.info("Created order orderId={} state={} category={} itemCount={}",
                saved.getId(), saved.getState(), saved.getCategory(), saved.getItems().size());
        return new CreateOrderResult(toResponse(saved), false);
    }

    @Transactional(readOnly = true)
    public OrderResponse findById(UUID id) {
        Order order = load(id);
        log.info("Found order orderId={} state={}", order.getId(), order.getState());
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public PagedResponse<OrderResponse> list(Category categoryFilter, int limit, int offset) {
        int clampedLimit = Math.min(limit, MAX_LIMIT);
        if (limit != clampedLimit) {
            log.info("Clamped order list limit requestedLimit={} clampedLimit={}", limit, clampedLimit);
        }
        OffsetPageRequest pageRequest = new OffsetPageRequest(clampedLimit, offset);
        List<Order> orders = categoryFilter == null
                ? orderRepository.findAllByOrderByCreatedAtDesc(pageRequest)
                : orderRepository.findByCategoryOrderByCreatedAtDesc(categoryFilter, pageRequest);
        List<OrderResponse> items = orders.stream().map(this::toResponse).toList();
        long total = categoryFilter == null ? orderRepository.count() : orderRepository.countByCategory(categoryFilter);
        log.info("Listed orders category={} returned={} total={} limit={} offset={}",
                categoryFilter, items.size(), total, clampedLimit, offset);
        return new PagedResponse<>(items, total, clampedLimit, offset);
    }

    public OrderResponse patch(UUID id, PatchOrderRequest request) {
        Order order = load(id);
        OrderState previousState = order.getState();
        log.info("Patching order orderId={} currentState={} hasStatePatch={} hasItemsPatch={} hasPaymentPatch={}",
                order.getId(), previousState, request.state() != null, request.orderItems() != null, request.paymentMethod() != null);
        ensureOrderCanBePatched(order);
        applyStatePatch(order, request);
        ensureSubmittedOrderPayloadIsNotChanged(order, request);
        applyOrderItemsPatch(order, request);
        applyPaymentMethodPatch(order, request);

        Order saved = orderRepository.save(order);
        log.info("Patched order orderId={} previousState={} currentState={} itemCount={}",
                saved.getId(), previousState, saved.getState(), saved.getItems().size());
        return toResponse(saved);
    }

    private void ensureOrderCanBePatched(Order order) {
        if (order.getState() == OrderState.CONFIRMED) {
            throw new OrderNotEditableException(order.getId(), order.getState());
        }
    }

    private void applyStatePatch(Order order, PatchOrderRequest request) {
        if (request.state() == null) {
            return;
        }
        if (request.state().isEmpty()) {
            throw new BadRequestException("state cannot be null");
        }
        log.info("Applying order state transition orderId={} from={} to={}",
                order.getId(), order.getState(), request.state().get());
        order.getState().validateTransitionTo(request.state().get());
        order.setState(request.state().get());
    }

    private void ensureSubmittedOrderPayloadIsNotChanged(Order order, PatchOrderRequest request) {
        if (order.getState() == OrderState.SUBMITTED && hasPayloadPatch(request)) {
            throw new OrderNotEditableException("payload fields cannot be changed after submission");
        }
    }

    private boolean hasPayloadPatch(PatchOrderRequest request) {
        return request.orderItems() != null || request.paymentMethod() != null;
    }

    private void applyOrderItemsPatch(Order order, PatchOrderRequest request) {
        if (request.orderItems() == null) {
            return;
        }
        if (request.orderItems().isEmpty()) {
            throw new BadRequestException("orderItems cannot be null");
        }
        List<OrderItemRequest> items = request.orderItems().get();
        if (items == null || items.isEmpty()) {
            throw new BadRequestException("orderItems must contain at least one item");
        }
        validateItemContents(items);
        validateOfferings(items);
        order.replaceItems(toItems(items));
        log.info("Replaced order items orderId={} itemCount={}", order.getId(), items.size());
    }

    private void applyPaymentMethodPatch(Order order, PatchOrderRequest request) {
        if (request.paymentMethod() == null) {
            return;
        }
        if (request.paymentMethod().isEmpty()) {
            throw new BadRequestException("paymentMethod is required");
        }
        PaymentMethodRequest paymentMethod = request.paymentMethod().get();
        validatePaymentMethod(paymentMethod);
        order.setPaymentType(paymentMethod.type());
        order.setIban(normalizedIban(paymentMethod));
        log.info("Updated order payment method orderId={} paymentType={}", order.getId(), paymentMethod.type());
    }

    private Order load(UUID id) {
        return orderRepository.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    private void validateOfferings(List<OrderItemRequest> items) {
        items.forEach(item -> catalogClient.validateOffering(item.productOfferingId()));
    }

    private void validateItemContents(List<OrderItemRequest> items) {
        for (OrderItemRequest item : items) {
            if (item.productOfferingId() == null || item.productOfferingId().isBlank()) {
                throw new BadRequestException("productOfferingId must not be blank");
            }
            if (item.quantity() == null || item.quantity() < 1) {
                throw new BadRequestException("quantity must be greater than or equal to 1");
            }
        }
    }

    private void validatePaymentMethod(PaymentMethodRequest paymentMethod) {
        if (paymentMethod == null || paymentMethod.type() == null) {
            throw new BadRequestException("paymentMethod.type is required");
        }
        if (paymentMethod.type() == PaymentType.DIRECT_DEBIT
                && (paymentMethod.iban() == null || paymentMethod.iban().isBlank())) {
            throw new BadRequestException("iban is required for DIRECT_DEBIT");
        }
    }

    private String normalizedIban(PaymentMethodRequest paymentMethod) {
        return paymentMethod.type() == PaymentType.DIRECT_DEBIT ? paymentMethod.iban() : null;
    }

    private List<OrderItem> toItems(List<OrderItemRequest> items) {
        return items.stream()
                .map(item -> new OrderItem(item.productOfferingId(), item.quantity()))
                .toList();
    }

    private OrderResponse toResponse(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getState(),
                order.getCategory(),
                new CustomerRef(order.getCustomerId()),
                new SiteRef(order.getSiteId()),
                order.getItems().stream()
                        .map(item -> new OrderItemResponse(item.getProductOfferingId(), item.getQuantity()))
                        .toList(),
                new PaymentMethodResponse(order.getPaymentType(), order.getIban()),
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
    }
}
