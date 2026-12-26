package com.expmart_back.backend.product;

import java.math.BigDecimal;

public record ProductView(Long id, String name, String category, String image, BigDecimal newPrice,
		BigDecimal oldPrice) {

	public static ProductView of(Product product) {
		return new ProductView(product.getId(), product.getName(), product.getCategory(), product.getImage(),
				product.getNewPrice(), product.getOldPrice());
	}

}
