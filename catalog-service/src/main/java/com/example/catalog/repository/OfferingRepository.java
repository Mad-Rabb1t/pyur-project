package com.example.catalog.repository;

import com.example.catalog.domain.ProductOffering;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OfferingRepository extends JpaRepository<ProductOffering, String> {
}
