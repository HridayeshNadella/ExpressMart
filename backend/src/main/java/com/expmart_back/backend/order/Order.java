package com.expmart_back.backend.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.expmart_back.backend.cart.CartItem;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	private Long userId;
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Setter
	private OrderStatus status;
	/** What the order costs, after any discount. */
	private BigDecimal total;
	/** Empty if no promo code was used. */
	private String promoCode;
	private BigDecimal discount;
	/** Taken from the customer's demo money. 0 for orders placed before demo money existed. */
	private BigDecimal paid;
	private Instant createdAt;
	/** Empty until the order ships. */
	private Instant shippedAt;
	/** Empty until the order arrives. */
	private Instant deliveredAt;
	@OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
	@OrderBy("id")
	private List<OrderItem> items = new ArrayList<>();

	/** The promo code can be null. */
	Order(Long userId, List<CartItem> cart, PromoCode promo) {
		this.userId = userId;
		this.status = OrderStatus.PLACED;
		this.createdAt = Instant.now();
		cart.forEach((item) -> this.items.add(new OrderItem(this, item)));
		BigDecimal fullPrice = this.items.stream().map(OrderItem::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
		this.total = (promo == null) ? fullPrice
				: this.items.stream().map((item) -> item.lineTotal(promo)).reduce(BigDecimal.ZERO, BigDecimal::add);
		this.promoCode = (promo == null) ? null : promo.name();
		this.discount = fullPrice.subtract(this.total);
		this.paid = this.total;
	}

	/** Placed becomes shipped, and shipped becomes delivered. */
	void moveOn() {
		switch (status) {
			case PLACED -> {
				status = OrderStatus.SHIPPED;
				shippedAt = Instant.now();
			}
			case SHIPPED -> {
				status = OrderStatus.DELIVERED;
				deliveredAt = Instant.now();
			}
			default -> throw new IllegalStateException("A " + status + " order can't move on");
		}
	}

	BigDecimal refunded() {
		return status == OrderStatus.CANCELLED ? paid : BigDecimal.ZERO;
	}

}
