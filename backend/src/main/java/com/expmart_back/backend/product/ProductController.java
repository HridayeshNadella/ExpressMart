package com.expmart_back.backend.product;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
class ProductController {

	private final ProductRepository products;

	@GetMapping
	List<ProductView> list(@RequestParam(required = false) String category) {
		List<Product> found = (category == null) ? products.findAllByOrderById()
				: products.findByCategoryOrderById(category);
		return found.stream().map(ProductView::of).toList();
	}

	@GetMapping("/{id}")
	ProductView get(@PathVariable Long id) {
		return products.findById(id)
			.map(ProductView::of)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
	}

}
