package com.expmart_back.backend.order;

import java.util.List;

import com.expmart_back.backend.common.UserId;
import com.expmart_back.backend.order.OrderService.OrderView;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
class OrderController {

	private final OrderService orders;

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	OrderView checkout(@UserId Long userId, @RequestBody(required = false) CheckoutRequest request) {
		return orders.checkout(userId, (request == null) ? null : request.promoCode());
	}

	@GetMapping
	List<OrderView> list(@UserId Long userId) {
		return orders.list(userId);
	}

	@GetMapping("/{id}")
	OrderView get(@UserId Long userId, @PathVariable Long id) {
		return orders.get(userId, id);
	}

	@PostMapping("/{id}/cancel")
	OrderView cancel(@UserId Long userId, @PathVariable Long id) {
		return orders.cancel(userId, id);
	}

	record CheckoutRequest(String promoCode) {
	}

}
