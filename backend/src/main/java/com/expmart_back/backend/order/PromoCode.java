package com.expmart_back.backend.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** The codes customers can use at checkout. To add one, add a line here. */
@Getter
@RequiredArgsConstructor
enum PromoCode {

	EXPRESS10(10), EXPRESS20(20);

	private final int percent;

	/** Small letters and spaces around the code are fine. */
	static PromoCode find(String text) {
		return Arrays.stream(values())
			.filter((code) -> code.name().equalsIgnoreCase(text.strip()))
			.findFirst()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid promo code"));
	}

	/** Rounded to the cent for each product, as the cart shows it, so the prices always add up to the total. */
	BigDecimal apply(BigDecimal price) {
		return price.multiply(BigDecimal.valueOf(100 - percent)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
	}

}
