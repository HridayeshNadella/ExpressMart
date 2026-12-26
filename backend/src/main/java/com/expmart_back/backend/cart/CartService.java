package com.expmart_back.backend.cart;

import java.math.BigDecimal;
import java.util.List;

import com.expmart_back.backend.product.Product;
import com.expmart_back.backend.product.ProductRepository;
import com.expmart_back.backend.product.ProductView;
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
class CartService {

	static final int MAX_QUANTITY = 99;

	private final CartItemRepository items;
	private final ProductRepository products;
	private final UserRepository users;

	@Transactional(readOnly = true)
	public CartView get(Long userId) {
		return CartView.of(items.findByUserIdOrderById(userId));
	}

	public CartView add(Long userId, Long productId, String size, int quantity) {
		lock(userId);
		CartItem item = items.findByUserIdAndProductIdAndSize(userId, productId, size).orElse(null);
		int newQuantity = quantity + (item == null ? 0 : item.getQuantity());
		if (newQuantity > MAX_QUANTITY) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"You can have at most " + MAX_QUANTITY + " of one product in the same size");
		}
		if (item == null) {
			Product product = products.findById(productId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
			items.save(new CartItem(userId, product, size, newQuantity));
		}
		else {
			item.setQuantity(newQuantity);
		}
		return get(userId);
	}

	/** Sets the exact quantity; 0 takes the product out of the cart. */
	public CartView setQuantity(Long userId, Long productId, String size, int quantity) {
		lock(userId);
		CartItem item = items.findByUserIdAndProductIdAndSize(userId, productId, size)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "This product is not in your cart"));
		if (quantity == 0) {
			items.delete(item);
		}
		else {
			item.setQuantity(quantity);
		}
		return get(userId);
	}

	public CartView remove(Long userId, Long productId, String size) {
		lock(userId);
		items.findByUserIdAndProductIdAndSize(userId, productId, size).ifPresent(items::delete);
		return get(userId);
	}

	private void lock(Long userId) {
		users.lockById(userId).orElseThrow(AuthService::accountGone);
	}

	record CartView(List<Line> items, int count, BigDecimal total) {

		static CartView of(List<CartItem> items) {
			List<Line> lines = items.stream().map(Line::of).toList();
			return new CartView(lines, lines.stream().mapToInt(Line::quantity).sum(),
					lines.stream().map(Line::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
		}

	}

	record Line(ProductView product, String size, int quantity, BigDecimal lineTotal) {

		static Line of(CartItem item) {
			return new Line(ProductView.of(item.getProduct()), item.getSize(), item.getQuantity(),
					item.getProduct().getNewPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
		}

	}

}
