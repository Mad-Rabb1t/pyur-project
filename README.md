# Customer Order Platform

## How to run

Run the full stack with:

```bash
docker compose up --build
```

The order service is available on `:8080` and the catalog service is available on `:8081`.

The catalog database is pre-seeded with these product offering IDs:

- `po-1`
- `po-2`
- `po-3`

## What is built and what is left out

This repository contains a Maven multi-module Spring Boot platform with an order service, a catalog service, one shared Postgres container, Flyway-owned schemas, synchronous catalog validation, RFC 7807 error responses, idempotent order creation, and JSON Merge Patch order updates.

The scope intentionally excludes authentication, asynchronous catalog calls, a circuit breaker, and cursor pagination.

## API quick reference

### Request shapes

Create an order:

```bash
curl -i -X POST http://localhost:8080/customer-orders \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-key-1" \
  -d '{
    "category": "B2C",
    "customer": { "id": "cust-1" },
    "site": { "id": "site-1" },
    "orderItems": [
      { "productOfferingId": "po-1", "quantity": 1 }
    ],
    "paymentMethod": { "type": "INVOICE" }
  }'
```

List orders with offset pagination and an optional category filter:

```bash
curl -i "http://localhost:8080/customer-orders?category=B2C&limit=20&offset=0"
```

Fetch one order:

```bash
curl -i http://localhost:8080/customer-orders/{orderId}
```

Patch state with JSON Merge Patch:

```bash
curl -i -X PATCH http://localhost:8080/customer-orders/{orderId} \
  -H "Content-Type: application/merge-patch+json" \
  -d '{ "state": "PREVIEW" }'
```

Patch payload fields while the order is still editable:

```bash
curl -i -X PATCH http://localhost:8080/customer-orders/{orderId} \
  -H "Content-Type: application/merge-patch+json" \
  -d '{
    "orderItems": [
      { "productOfferingId": "po-2", "quantity": 2 }
    ],
    "paymentMethod": {
      "type": "DIRECT_DEBIT",
      "iban": "DE89370400440532013000"
    }
  }'
```

Catalog lookup:

```bash
curl -i http://localhost:8081/product-offerings/po-1
curl -i http://localhost:8081/product-offerings
```

### Status codes

| Endpoint / case | Status | Notes |
|---|---:|---|
| `POST /customer-orders` valid request | `201` | Returns the order, plus `Location: /customer-orders/{id}`. |
| `POST /customer-orders` same idempotency key and same payload | `201` | Returns the same order with `Idempotency-Replayed: true`. |
| `GET /customer-orders/{id}` found | `200` | Returns the order. |
| `GET /customer-orders` | `200` | Returns `{ items, total, limit, offset }`. |
| `PATCH /customer-orders/{id}` valid patch | `200` | Returns the updated order. |
| `GET /product-offerings/{id}` found | `200` | Returns the catalog offering. |
| Missing order or product offering | `404` | Unknown `productOfferingId` is treated as not found because the catalog resource does not exist. |
| Bean validation, malformed JSON, invalid payment method, invalid patch nulls | `400` | Uses RFC 7807; validation failures include `violations`. |
| Invalid state transition, non-editable order, idempotency key reused with different payload | `409` | The request conflicts with current resource state or idempotency history. |
| Catalog timeout, connection error, or unexpected catalog status | `503` | Catalog dependency is unavailable after retry attempts. |

## Decisions and tradeoffs

### State machine design 
Order transition logic lives in `OrderState`, so the allowed transitions are centralized and easy to test.

### PATCH semantics 
The order service accepts JSON Merge Patch. Optional patch fields use `@JsonSetter(nulls = Nulls.AS_EMPTY)` with Jackson's JDK 8 module, so a missing field leaves the `Optional` reference as `null` and is skipped, while an explicit JSON `null` becomes `Optional.empty()` and is handled as an explicit clear request.

### PATCH implementation shape
`OrderController` delegates merge-patch parsing to `PatchOrderRequestReader` in `api.support`, keeping the controller thin while preserving the explicit absent/null/value semantics. `OrderService.patch()` is broken into named private steps for editability checks, state transitions, submitted-order payload protection, item replacement, and payment method updates.

### Request body hashing
Idempotency hashing is handled by `RequestBodyHasher` in `api.support`. It hashes the cached raw request body instead of a reserialized DTO, so replay detection is based on what the client actually sent.

### Idempotency
Idempotency records store the client key and a SHA-256 payload hash. Reusing the same key and payload replays the original order, reusing the same key with a different payload returns a conflict. The unique primary key on `idempotency_keys.key` is the concurrency guard, and `DataIntegrityViolationException` is handled by resolving the stored record. Keys are cleaned up after 24 hours by a scheduled job. `24h` was chosen because it covers most practical retry windows, including client retries, network timeouts, and user double-submits, while keeping the table bounded. It can be extended later based on observed load, retry behavior, and user interaction patterns. The cleanup cadence comes from `idempotency.cleanup.cron` and defaults to hourly (`0 0 * * * *`). The expiry value is configured as `PT24H`, an ISO-8601 duration equivalent to `Duration.ofHours(24)`.

### Idempotency storage 
Idempotency is stored in Postgres rather than an in-memory cache so the replay guarantee survives service restarts and remains transactional with order persistence. A cache such as Redis could be introduced for a higher-throughput system, but it would need a resilience strategy for restarts, eviction, failover, and cache loss. If Redis were the only store and keys disappeared, duplicate order creation could become possible; a safer extension would use Redis with persistence/replication or keep Postgres as the durable source of truth.

### Catalog interaction
Order creation and item replacement synchronously validate offerings through `CatalogClient`. This keeps order transitions immediate: the request is either accepted with known-valid offerings or rejected before anything is persisted. The HTTP client uses a 3 second connect timeout and 5 second read timeout. A catalog `404` becomes `ProductOfferingNotFoundException`; timeouts, connection errors, and unexpected statuses become `CatalogUnavailableException` and return `503`. An asynchronous design could be considered if catalog checks were slow, expensive, rate-limited, or delegated to external systems. In that model the order might move through an intermediate state such as `PENDING_CATALOG_VALIDATION` before becoming previewable/submittable, but that adds operational complexity and eventual-consistency behavior that is not considered for this synchronous API.

### Retry policy 
Only `CatalogUnavailableException` is retried because it represents transient infrastructure failure. `ProductOfferingNotFoundException` is explicitly excluded because a missing offering is deterministic and retrying would waste latency. The policy uses `maxAttempts = 2` and a fixed 200 ms backoff.

`404` for unknown `productOfferingId`: the offering was looked up in the catalog and does not exist, so the response is resource-not-found rather than a semantic validation error.

### Persistence 
Order items are stored in a separate `order_items` table instead of a JSON column. The `Order` aggregate uses `orphanRemoval = true`, which makes PATCH replacement semantics delete removed rows automatically.

### Listing orders 
List queries go through `OrderRepository`, keeping persistence details behind the repository boundary. `OffsetPageRequest` preserves the API's `limit`/`offset` semantics while still using Spring Data repository methods.

### Query parameter validation
`GET /customer-orders` validates `limit` and `offset` with Bean Validation annotations on the controller. Negative values return `400` with a `violations` list. Large positive `limit` values are not rejected with `@Max`; they are clamped to `100` in the service rather than rejecting as a bad request.

### Validation placement
Controllers handle transport-level validation: request body shape, required DTO fields, nested DTO constraints, query parameter constraints, and merge-patch parsing. The service layer handles business validation that needs domain context or external checks: DIRECT_DEBIT requires a non-blank IBAN, product offerings must exist in the catalog, confirmed/submitted orders restrict what can change, idempotency payloads must match, and state transitions must be allowed by `OrderState`. This split keeps controllers thin while keeping business rules close to the order workflow.

### Error shape 
Errors use Spring Boot's RFC 7807 `ProblemDetail`, with consistent `status`, `title`, and `detail` fields. Bean validation errors also include a `violations` extension.

### Logging 
Both services use SLF4J logs at meaningful boundaries. Controllers log request entry, services log business lifecycle events, catalog validation logs success and failure paths, cleanup logs deleted key counts, and exception handlers log rejected requests or unavailable dependencies. Sensitive values such as IBANs, raw request bodies, payload hashes, and idempotency keys are intentionally not logged.

## Known limitations

There is no circuit breaker, idempotency expiry is cleanup-job based rather than exact-to-the-second, logs are local application logs rather than centralized tracing, and catalog unavailability always returns a hard `503` with no cached fallback.
