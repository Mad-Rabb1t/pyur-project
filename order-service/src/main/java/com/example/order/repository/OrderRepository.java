package com.example.order.repository;

import com.example.order.domain.Category;
import com.example.order.domain.Order;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {
    List<Order> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<Order> findByCategoryOrderByCreatedAtDesc(Category category, Pageable pageable);

    long countByCategory(Category category);
}
