package com.expmart_back.backend.cart;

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
import lombok.Setter;

@Entity
@Table(name = "cart_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CartItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	private Long userId;
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Product product;
	private String size;
	@Setter
	private int quantity;

	CartItem(Long userId, Product product, String size, int quantity) {
		this.userId = userId;
		this.product = product;
		this.size = size;
		this.quantity = quantity;
	}

}
