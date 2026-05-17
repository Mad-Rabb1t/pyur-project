package com.example.catalog.service;

import com.example.catalog.domain.ProductOffering;
import com.example.catalog.repository.OfferingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class OfferingService {

    private static final Logger log = LoggerFactory.getLogger(OfferingService.class);

    private final OfferingRepository repository;

    public OfferingService(OfferingRepository repository) {
        this.repository = repository;
    }

    public Optional<ProductOffering> findById(String id) {
        Optional<ProductOffering> offering = repository.findById(id);
        log.info("Looked up product offering productOfferingId={} found={}", id, offering.isPresent());
        return offering;
    }

    public List<ProductOffering> findAll() {
        List<ProductOffering> offerings = repository.findAll();
        log.info("Loaded product offerings count={}", offerings.size());
        return offerings;
    }
}
