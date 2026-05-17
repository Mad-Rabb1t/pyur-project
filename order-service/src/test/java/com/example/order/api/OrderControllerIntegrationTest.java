package com.example.order.api;

import com.example.order.OrderServiceApplication;
import com.example.order.repository.IdempotencyRecordRepository;
import com.example.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@Testcontainers
@SpringBootTest(classes = OrderServiceApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OrderControllerIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("orders")
            .withUsername("app")
            .withPassword("secret");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("catalog.base-url", () -> "http://catalog.test");
    }

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    RestClient.Builder catalogRestClientBuilder;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    IdempotencyRecordRepository idempotencyRecordRepository;

    MockRestServiceServer catalogServer;

    @BeforeEach
    void setUp() {
        catalogServer = MockRestServiceServer.bindTo(catalogRestClientBuilder).build();
        idempotencyRecordRepository.deleteAll();
        orderRepository.deleteAll();
    }

    @Test
    void postValidPayloadCreatesDraftOrder() {
        expectOffering("po-1");

        ResponseEntity<Map> response = post(validPayload("po-1"), null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).containsEntry("state", "DRAFT");
        assertThat(response.getBody()).containsKey("id");
        catalogServer.verify();
    }

    @Test
    void postUnknownProductOfferingReturns404WithoutRetry() {
        catalogServer.expect(ExpectedCount.once(), requestTo("http://catalog.test/product-offerings/missing"))
                .andRespond(withResourceNotFound());

        ResponseEntity<Map> response = post(validPayload("missing"), null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        catalogServer.verify();
    }

    @Test
    void postCatalogUnavailableReturns503AfterRetry() {
        catalogServer.expect(ExpectedCount.twice(), requestTo("http://catalog.test/product-offerings/po-1"))
                .andRespond(withServerError());

        ResponseEntity<Map> response = post(validPayload("po-1"), null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        catalogServer.verify();
    }

    @Test
    void postCatalogConnectionFailureReturns503AfterRetry() {
        catalogServer.expect(ExpectedCount.twice(), requestTo("http://catalog.test/product-offerings/po-1"))
                .andRespond(request -> {
                    throw new ResourceAccessException("connection refused");
                });

        ResponseEntity<Map> response = post(validPayload("po-1"), null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        catalogServer.verify();
    }

    @Test
    void postMissingRequiredFieldReturnsViolations() {
        String payload = """
                {
                  "category": "B2C",
                  "site": {"id": "site-1"},
                  "orderItems": [{"productOfferingId": "po-1", "quantity": 1}],
                  "paymentMethod": {"type": "INVOICE"}
                }
                """;

        ResponseEntity<Map> response = post(payload, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsKey("violations");
    }

    @Test
    void postSameIdempotencyKeyAndPayloadReplays() {
        expectOffering("po-1");
        String payload = validPayload("po-1");

        ResponseEntity<Map> first = post(payload, "idem-1");
        ResponseEntity<Map> second = post(payload, "idem-1");

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getHeaders().getFirst("Idempotency-Replayed")).isEqualTo("true");
        assertThat(second.getBody().get("id")).isEqualTo(first.getBody().get("id"));
        catalogServer.verify();
    }

    @Test
    void postSameIdempotencyKeyWithDifferentPayloadConflicts() {
        expectOffering("po-1");
        post(validPayload("po-1"), "idem-2");

        ResponseEntity<Map> response = post(validPayload("po-2"), "idem-2");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        catalogServer.verify();
    }

    @Test
    void patchDraftToPreviewSucceeds() {
        String id = createOrder("po-1");

        ResponseEntity<Map> response = patch(id, "{\"state\":\"PREVIEW\"}");

        assertThat(response.getStatusCode()).as(String.valueOf(response.getBody())).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("state", "PREVIEW");
    }

    @Test
    void patchDraftToConfirmedConflicts() {
        String id = createOrder("po-1");

        ResponseEntity<Map> response = patch(id, "{\"state\":\"CONFIRMED\"}");

        assertThat(response.getStatusCode()).as(String.valueOf(response.getBody())).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void patchPayloadFieldOnSubmittedOrderConflicts() {
        String id = submittedOrder();

        ResponseEntity<Map> response = patch(id, "{\"orderItems\":[{\"productOfferingId\":\"po-1\",\"quantity\":2}]}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void patchAnyFieldOnConfirmedOrderConflicts() {
        String id = submittedOrder();
        patch(id, "{\"state\":\"CONFIRMED\"}");

        ResponseEntity<Map> response = patch(id, "{\"state\":\"DRAFT\"}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void getNonExistentOrderReturns404() {
        ResponseEntity<Map> response = restTemplate.getForEntity(
                "/customer-orders/00000000-0000-0000-0000-000000000001",
                Map.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void listWithCategoryFilterOnlyReturnsMatchingOrders() {
        createOrder("po-1", "B2B");
        createOrder("po-1", "B2C");

        ResponseEntity<Map> response = restTemplate.getForEntity("/customer-orders?category=B2B", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((Integer) response.getBody().get("total")).isEqualTo(1);
        assertThat(response.getBody().get("items").toString()).contains("B2B").doesNotContain("B2C");
    }

    @Test
    void listRejectsNegativeLimitWithViolations() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/customer-orders?limit=-1", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsKey("violations");
        assertThat(response.getBody().get("violations").toString()).contains("limit");
    }

    private String createOrder(String offeringId) {
        return createOrder(offeringId, "B2C");
    }

    private String createOrder(String offeringId, String category) {
        expectOffering(offeringId);
        ResponseEntity<Map> response = post(validPayload(offeringId, category), null);
        assertThat(response.getStatusCode()).as(String.valueOf(response.getBody())).isEqualTo(HttpStatus.CREATED);
        catalogServer.verify();
        catalogServer.reset();
        return response.getBody().get("id").toString();
    }

    private String submittedOrder() {
        String id = createOrder("po-1");
        patch(id, "{\"state\":\"PREVIEW\"}");
        patch(id, "{\"state\":\"SUBMITTED\"}");
        return id;
    }

    private void expectOffering(String id) {
        catalogServer.expect(ExpectedCount.once(), requestTo("http://catalog.test/product-offerings/" + id))
                .andRespond(withSuccess());
    }

    private ResponseEntity<Map> post(String payload, String idempotencyKey) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (idempotencyKey != null) {
            headers.set("Idempotency-Key", idempotencyKey);
        }
        return restTemplate.postForEntity("/customer-orders", new HttpEntity<>(payload, headers), Map.class);
    }

    private ResponseEntity<Map> patch(String id, String payload) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.valueOf("application/merge-patch+json"));
        return restTemplate.exchange("/customer-orders/" + id, HttpMethod.PATCH, new HttpEntity<>(payload, headers), Map.class);
    }

    private String validPayload(String offeringId) {
        return validPayload(offeringId, "B2C");
    }

    private String validPayload(String offeringId, String category) {
        return """
                {
                  "category": "%s",
                  "customer": {"id": "cust-1"},
                  "site": {"id": "site-1"},
                  "orderItems": [{"productOfferingId": "%s", "quantity": 1}],
                  "paymentMethod": {"type": "INVOICE"}
                }
                """.formatted(category, offeringId);
    }
}
