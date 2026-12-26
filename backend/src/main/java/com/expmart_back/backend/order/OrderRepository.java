package com.expmart_back.backend.order;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {

	@EntityGraph(attributePaths = "items")
	List<Order> findByUserIdOrderByIdDesc(Long userId);

	@EntityGraph(attributePaths = "items")
	Optional<Order> findByIdAndUserId(Long id, Long userId);

	List<OrderKey> findTop100ByStatusAndCreatedAtBeforeOrderById(OrderStatus status, Instant time);

	List<OrderKey> findTop100ByStatusAndShippedAtBeforeOrderById(OrderStatus status, Instant time);

	interface OrderKey {

		Long getId();

		Long getUserId();

	}

}
