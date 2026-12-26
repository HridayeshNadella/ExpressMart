package com.expmart_back.backend.cart;

import com.expmart_back.backend.cart.CartService.CartView;
import com.expmart_back.backend.common.UserId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Every method returns the whole cart, so the page can show it without asking again. */
@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
class CartController {

	private final CartService cart;

	@GetMapping
	CartView get(@UserId Long userId) {
		return cart.get(userId);
	}

	@PostMapping("/items")
	CartView add(@UserId Long userId, @Valid @RequestBody AddRequest request) {
		return cart.add(userId, request.productId(), request.size(),
				request.quantity() == null ? 1 : request.quantity());
	}

	@PutMapping("/items/{productId}/{size}")
	CartView setQuantity(@UserId Long userId, @PathVariable Long productId, @PathVariable String size,
			@Valid @RequestBody QuantityRequest request) {
		return cart.setQuantity(userId, productId, size, request.quantity());
	}

	@DeleteMapping("/items/{productId}/{size}")
	CartView remove(@UserId Long userId, @PathVariable Long productId, @PathVariable String size) {
		return cart.remove(userId, productId, size);
	}

	record AddRequest(@NotNull(message = "Product is required") Long productId,
			@NotNull(message = "Please choose a size")
			@Pattern(regexp = "S|M|L|XL|XXL", message = "Please choose a size") String size,
			@Min(value = 1, message = "Quantity must be at least 1")
			@Max(value = CartService.MAX_QUANTITY, message = "Quantity is too large") Integer quantity) {
	}

	record QuantityRequest(@NotNull(message = "Quantity is required")
			@Min(value = 0, message = "Quantity can't be negative")
			@Max(value = CartService.MAX_QUANTITY, message = "Quantity is too large") Integer quantity) {
	}

}
