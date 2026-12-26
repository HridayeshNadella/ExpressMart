package com.expmart_back.backend.order;

import java.math.BigDecimal;

import com.expmart_back.backend.cart.CartItem;
import com.expmart_back.backend.product.Product;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "order_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Order order;
	private Long productId;
	private String productName;
	private String image;
	/** Empty for orders placed before sizes existed. */
	private String size;
	private BigDecimal unitPrice;
	private int quantity;

	OrderItem(Order order, CartItem item) {
		Product product = item.getProduct();
		this.order = order;
		this.productId = product.getId();
		this.productName = product.getName();
		this.image = product.getImage();
		this.unitPrice = product.getNewPrice();
		this.size = item.getSize();
		this.quantity = item.getQuantity();
	}

	BigDecimal lineTotal() {
		return unitPrice.multiply(BigDecimal.valueOf(quantity));
	}

	BigDecimal lineTotal(PromoCode promo) {
		return promo.apply(unitPrice).multiply(BigDecimal.valueOf(quantity));
	}

}
