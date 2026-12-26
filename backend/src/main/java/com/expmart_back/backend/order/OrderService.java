package com.expmart_back.backend.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.expmart_back.backend.cart.CartItem;
import com.expmart_back.backend.cart.CartItemRepository;
import com.expmart_back.backend.user.AuthService;
import com.expmart_back.backend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional
class OrderService {

	private final OrderRepository orders;
	private final CartItemRepository cartItems;
	private final UserRepository users;

	/** Turns the cart into an order and empties the cart. No payment is taken. */
	public OrderView checkout(Long userId) {
		lock(userId);
		List<CartItem> cart = cartItems.findByUserIdOrderById(userId);
		if (cart.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your cart is empty");
		}
		Order order = orders.save(new Order(userId, cart));
		cartItems.deleteAll(cart);
		return OrderView.of(order);
	}

	@Transactional(readOnly = true)
	public List<OrderView> list(Long userId) {
		return orders.findByUserIdOrderByIdDesc(userId).stream().map(OrderView::of).toList();
	}

	@Transactional(readOnly = true)
	public OrderView get(Long userId, Long orderId) {
		return OrderView.of(find(userId, orderId));
	}

	public OrderView cancel(Long userId, Long orderId) {
		lock(userId);
		Order order = find(userId, orderId);
		if (order.getStatus() != OrderStatus.PLACED) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"This order can't be cancelled: it is already " + order.getStatus().name().toLowerCase());
		}
		order.setStatus(OrderStatus.CANCELLED);
		return OrderView.of(order);
	}

	/** Someone else's order looks the same as one that doesn't exist. */
	private Order find(Long userId, Long orderId) {
		return orders.findByIdAndUserId(orderId, userId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
	}

	private void lock(Long userId) {
		users.lockById(userId).orElseThrow(AuthService::accountGone);
	}

	record OrderView(Long id, OrderStatus status, BigDecimal total, Instant createdAt, List<ItemView> items) {

		static OrderView of(Order order) {
			return new OrderView(order.getId(), order.getStatus(), order.getTotal(), order.getCreatedAt(),
					order.getItems().stream().map(ItemView::of).toList());
		}

	}

	record ItemView(Long productId, String productName, String image, String size, BigDecimal unitPrice,
			int quantity, BigDecimal lineTotal) {

		static ItemView of(OrderItem item) {
			return new ItemView(item.getProductId(), item.getProductName(), item.getImage(), item.getSize(),
					item.getUnitPrice(), item.getQuantity(), item.lineTotal());
		}

	}

}
