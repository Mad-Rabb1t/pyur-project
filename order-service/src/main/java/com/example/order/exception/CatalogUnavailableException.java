package com.example.order.exception;

public class CatalogUnavailableException extends RuntimeException {
    public CatalogUnavailableException() {
        super("Catalog service is unavailable");
    }

    public CatalogUnavailableException(Throwable cause) {
        super("Catalog service is unavailable", cause);
    }
}
