package com.example.order.exception;

public class ProductOfferingNotFoundException extends RuntimeException {
    public ProductOfferingNotFoundException(String id) {
        super("Product offering not found: " + id);
    }
}
