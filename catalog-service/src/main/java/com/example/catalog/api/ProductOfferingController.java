package com.example.catalog.api;

import com.example.catalog.domain.ProductOffering;
import com.example.catalog.service.OfferingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/product-offerings")
public class ProductOfferingController {

    private static final Logger log = LoggerFactory.getLogger(ProductOfferingController.class);

    private final OfferingService service;

    public ProductOfferingController(OfferingService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    public ProductOfferingResponse findById(@PathVariable String id) {
        log.info("Received find product offering request productOfferingId={}", id);
        return service.findById(id)
                .map(ProductOfferingResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product offering not found: " + id));
    }

    @GetMapping
    public List<ProductOfferingResponse> findAll() {
        log.info("Received list product offerings request");
        List<ProductOfferingResponse> offerings = service.findAll().stream()
                .map(ProductOfferingResponse::from)
                .toList();
        log.info("Returning product offerings count={}", offerings.size());
        return offerings;
    }

    public record ProductOfferingResponse(String id, String name, BigDecimal price) {
        static ProductOfferingResponse from(ProductOffering offering) {
            return new ProductOfferingResponse(offering.getId(), offering.getName(), offering.getPrice());
        }
    }
}
