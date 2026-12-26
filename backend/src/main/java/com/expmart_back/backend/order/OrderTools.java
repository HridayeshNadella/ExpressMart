package com.expmart_back.backend.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import com.expmart_back.backend.order.OrderService.OrderView;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Tools the order support assistant can use. The customer always comes from the login token and is never
 * a parameter, so an assistant can't be talked into using someone else's orders.
 * <p>
 * Tools that change something must not have the readOnlyHint: the assistant asks the customer before it
 * runs one of those.
 */
@Component
@RequiredArgsConstructor
class OrderTools {

	private static final Logger log = LoggerFactory.getLogger(OrderTools.class);

	private static final int MAX_ORDERS = 20;

	private final OrderService orders;

	@McpTool(name = "find_orders", title = "Find orders", generateOutputSchema = true,
			description = "Finds the logged-in customer's own orders, newest first. Use it when the customer "
					+ "hasn't given an order number. Without filters it returns their latest orders.",
			annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
					openWorldHint = false))
	FoundOrders findOrders(
			@McpToolParam(required = false, description = "Only orders with this status") OrderStatus status,
			@McpToolParam(required = false,
					description = "Only orders with a product whose name contains this text, such as jacket") String product) {
		return answer(() -> {
			List<OrderInfo> found = orders.list(customerId())
				.stream()
				.filter((order) -> status == null || order.status() == status)
				.filter((order) -> product == null || hasProduct(order, product))
				.map(OrderInfo::of)
				.toList();
			return new FoundOrders(found.size(), found.stream().limit(MAX_ORDERS).toList());
		});
	}

	@McpTool(name = "get_order", title = "Get one order", generateOutputSchema = true,
			description = "Gets one of the logged-in customer's own orders by its order number, with its status, "
					+ "products, sizes and prices, and whether it can still be cancelled.",
			annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
					openWorldHint = false))
	OrderInfo getOrder(@McpToolParam(description = "The order number, such as 12") long orderId) {
		return answer(() -> OrderInfo.of(orders.get(customerId(), orderId)));
	}

	@McpTool(name = "cancel_order", title = "Cancel an order", generateOutputSchema = true,
			description = "Cancels one of the logged-in customer's own orders. Only works while the order's status is "
					+ "PLACED, and can't be undone. What the customer paid is refunded automatically. Use it only when the customer asks to cancel an order.",
			annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = true, idempotentHint = false,
					openWorldHint = false))
	OrderInfo cancelOrder(@McpToolParam(description = "The order number, such as 12") long orderId) {
		return answer(() -> OrderInfo.of(orders.cancel(customerId(), orderId)));
	}

	private static Long customerId() {
		return Long.valueOf(SecurityContextHolder.getContext().getAuthentication().getName());
	}

	private static boolean hasProduct(OrderView order, String text) {
		String wanted = text.strip().toLowerCase(Locale.ROOT);
		return order.items().stream().anyMatch((item) -> item.productName().toLowerCase(Locale.ROOT).contains(wanted));
	}

	/** The assistant sees the message of any error, so only messages meant for customers get through. */
	private static <T> T answer(Supplier<T> work) {
		try {
			return work.get();
		}
		catch (ResponseStatusException ex) {
			throw new IllegalArgumentException(ex.getReason());
		}
		catch (RuntimeException ex) {
			log.error("An order tool failed", ex);
			throw new IllegalStateException("Orders aren't available right now");
		}
	}

	record FoundOrders(int totalFound, List<OrderInfo> orders) {
	}

	record OrderInfo(long orderId, OrderStatus status, String placedAt, String shippedAt, String deliveredAt,
			String promoCode, BigDecimal discount, BigDecimal total, BigDecimal paid, BigDecimal refunded, boolean canBeCancelled, List<ItemInfo> items) {

		static OrderInfo of(OrderView order) {
			return new OrderInfo(order.id(), order.status(), order.createdAt().toString(),
					time(order.shippedAt()), time(order.deliveredAt()),
					order.promoCode() == null ? "none" : order.promoCode(), order.discount(), order.total(),
					order.paid(), order.refunded(), order.status() == OrderStatus.PLACED,
					order.items()
						.stream()
						.map((item) -> new ItemInfo(item.productName(), item.size() == null ? "not recorded" : item.size(),
								item.quantity(), item.unitPrice()))
						.toList());
		}

	}

	private static String time(Instant time) {
		return time == null ? "not yet" : time.toString();
	}

	record ItemInfo(String productName, String size, int quantity, BigDecimal unitPrice) {
	}

}
