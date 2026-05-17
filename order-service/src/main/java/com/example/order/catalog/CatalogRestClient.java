package com.example.order.catalog;

import com.example.order.exception.CatalogUnavailableException;
import com.example.order.exception.ProductOfferingNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class CatalogRestClient implements CatalogClient {

    private static final Logger log = LoggerFactory.getLogger(CatalogRestClient.class);

    private final RestClient.Builder restClientBuilder;

    public CatalogRestClient(RestClient.Builder catalogRestClientBuilder) {
        this.restClientBuilder = catalogRestClientBuilder;
    }

    @Retryable(
            retryFor = {CatalogUnavailableException.class},
            noRetryFor = {ProductOfferingNotFoundException.class},
            maxAttempts = 2,
            backoff = @Backoff(delay = 200)
    )
    @Override
    public void validateOffering(String productOfferingId) {
        try {
            log.info("Validating product offering with catalog productOfferingId={}", productOfferingId);
            restClientBuilder.build().get()
                    .uri("/product-offerings/{id}", productOfferingId)
                    .retrieve()
                    .onStatus(status -> status.value() == 404, (req, res) -> {
                        throw new ProductOfferingNotFoundException(productOfferingId);
                    })
                    .toBodilessEntity();
            log.info("Validated product offering productOfferingId={}", productOfferingId);
        } catch (ProductOfferingNotFoundException e) {
            log.warn("Product offering was not found in catalog productOfferingId={}", productOfferingId);
            throw e;
        } catch (Exception e) {
            log.error("Catalog validation failed productOfferingId={}", productOfferingId, e);
            throw new CatalogUnavailableException(e);
        }
    }
}
