package com.expmart_back.backend.order;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/promo-codes")
class PromoCodeController {

	/** Lets the cart show the discount. Checkout checks the code again. */
	@GetMapping("/check")
	PromoCodeView check(@RequestParam String code) {
		PromoCode found = PromoCode.find(code);
		return new PromoCodeView(found.name(), found.getPercent());
	}

	record PromoCodeView(String code, int percent) {
	}

}
