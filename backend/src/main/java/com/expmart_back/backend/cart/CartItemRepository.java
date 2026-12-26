package com.expmart_back.backend.cart;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

	@EntityGraph(attributePaths = "product")
	List<CartItem> findByUserIdOrderById(Long userId);

	Optional<CartItem> findByUserIdAndProductIdAndSize(Long userId, Long productId, String size);

}
