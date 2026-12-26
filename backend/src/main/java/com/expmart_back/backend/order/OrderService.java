package com.expmart_back.backend.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.expmart_back.backend.cart.CartItem;
import com.expmart_back.backend.cart.CartItemRepository;
import com.expmart_back.backend.user.AuthService;
import com.expmart_back.backend.user.User;
import com.expmart_back.backend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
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
	private final ApplicationEventPublisher events;

	/**
	 * Pays for the cart with the customer's demo money, turns it into an order and empties it. The promo code
	 * can be null.
	 */
	public OrderView checkout(Long userId, String promoCode) {
		PromoCode promo = (promoCode == null) ? null : PromoCode.find(promoCode);
		User user = lock(userId);
		List<CartItem> cart = cartItems.findByUserIdOrderById(userId);
		if (cart.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your cart is empty");
		}
		Order order = new Order(userId, cart, promo);
		if (!user.canPay(order.getTotal())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not enough demo money: this order costs $"
					+ dollars(order.getTotal()) + " and you have $" + dollars(user.getBalance()));
		}
		user.pay(order.getTotal());
		orders.save(order);
		cartItems.deleteAll(cart);
		events.publishEvent(new OrderPlaced(userId, order.getId()));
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

	/** Cancels the order and gives back what was paid for it. */
	public OrderView cancel(Long userId, Long orderId) {
		User user = lock(userId);
		Order order = find(userId, orderId);
		if (order.getStatus() != OrderStatus.PLACED) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"This order can't be cancelled: it is already " + order.getStatus().name().toLowerCase());
		}
		order.setStatus(OrderStatus.CANCELLED);
		user.refund(order.getPaid());
		return OrderView.of(order);
	}

	/**
	 * Ships or delivers the order. Cancelling holds the same lock, so if both happen at the same moment the
	 * second one sees what the first one did. Returns false if the order was no longer in the "from" status.
	 */
	public boolean moveOn(Long userId, Long orderId, OrderStatus from) {
		lock(userId);
		Order order = find(userId, orderId);
		if (order.getStatus() != from) {
			return false;
		}
		order.moveOn();
		return true;
	}

	/** Someone else's order looks the same as one that doesn't exist. */
	Order find(Long userId, Long orderId) {
		return orders.findByIdAndUserId(orderId, userId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
	}

	private static String dollars(BigDecimal amount) {
		BigDecimal shortest = amount.stripTrailingZeros();
		return (shortest.scale() > 0 ? amount.setScale(2) : shortest).toPlainString();
	}

	private User lock(Long userId) {
		return users.lockById(userId).orElseThrow(AuthService::accountGone);
	}

	record OrderPlaced(Long userId, Long orderId) {
	}

	record OrderView(Long id, OrderStatus status, String promoCode, BigDecimal discount, BigDecimal total,
			BigDecimal paid, BigDecimal refunded, Instant createdAt, Instant shippedAt, Instant deliveredAt,
			List<ItemView> items) {

		static OrderView of(Order order) {
			return new OrderView(order.getId(), order.getStatus(), order.getPromoCode(), order.getDiscount(),
					order.getTotal(), order.getPaid(), order.refunded(), order.getCreatedAt(),
					order.getShippedAt(), order.getDeliveredAt(),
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
