package com.expmart_back.backend;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import com.expmart_back.backend.order.Order;
import com.expmart_back.backend.order.OrderRepository;
import com.expmart_back.backend.order.OrderStatus;
import com.expmart_back.backend.order.ShippingJob;
import com.expmart_back.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiTest {

	private static final String PASSWORD = "correct horse";

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	OrderRepository orders;

	@Autowired
	JwtEncoder jwtEncoder;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	ShippingJob shipping;

	// Products

	@Test
	void anyoneCanSeeAllProductsWithTheNamesTheFrontendUses() throws Exception {
		mvc.perform(get("/api/products"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(36)))
			.andExpect(jsonPath("$[0].id").value(1))
			.andExpect(jsonPath("$[0].type").value("Jacket"))
			.andExpect(jsonPath("$[0].description").value(startsWith("Plush faux fur jacket")))
			.andExpect(jsonPath("$[?(@.type == '' || @.description == '')]", hasSize(0)))
			.andExpect(jsonPath("$[0].image").value("product_1.png"))
			.andExpect(jsonPath("$[0].new_price").value(50.00))
			.andExpect(jsonPath("$[0].old_price").value(80.50));
	}

	@Test
	void productsCanBeFilteredByCategory() throws Exception {
		for (String category : List.of("men", "women", "kid")) {
			mvc.perform(get("/api/products").param("category", category))
				.andExpect(jsonPath("$", hasSize(12)))
				.andExpect(jsonPath("$[*].category", everyItem(is(category))));
		}
	}

	@Test
	void oneProduct() throws Exception {
		mvc.perform(get("/api/products/36")).andExpect(jsonPath("$.new_price").value(85.00));
		mvc.perform(get("/api/products/999"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.detail").value("Product not found"));
		mvc.perform(get("/api/products/abc")).andExpect(status().isBadRequest());
	}

	// Accounts

	@Test
	void signupThenLogin() throws Exception {
		String email = newEmail();
		signup("Priya", email, PASSWORD).andExpect(status().isCreated())
			.andExpect(jsonPath("$.user.name").value("Priya"))
			.andExpect(content().string(not(containsString("password"))));
		assertThat(users.findByEmail(email).orElseThrow().getPasswordHash()).startsWith("$2").doesNotContain(PASSWORD);

		String token = token(login("  " + email.toUpperCase() + " ", PASSWORD).andExpect(status().isOk()));
		send(get("/api/auth/me"), token).andExpect(jsonPath("$.email").value(email));
	}

	@Test
	void anEmailCanOnlySignUpOnce() throws Exception {
		String email = newEmail();
		signup("One", email, PASSWORD).andExpect(status().isCreated());
		signup("Two", email.toUpperCase(), PASSWORD).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("An account with this email already exists"));
	}

	@Test
	void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
		String email = newEmail();
		signup("One", email, PASSWORD);
		login(email, "wrong password").andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.detail").value("Wrong email or password"));
		login(newEmail(), PASSWORD).andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.detail").value("Wrong email or password"));
	}

	@Test
	void badSignupsAreExplained() throws Exception {
		signup("", "not-an-email", "short").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail")
				.value("Enter a valid email address. Name is required. Password must have at least 8 characters"));
		signup("Long", newEmail(), "é".repeat(40)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Password is too long"));
		mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("{oops"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void privatePagesNeedAValidToken() throws Exception {
		mvc.perform(get("/api/cart")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/orders")).andExpect(status().isUnauthorized());
		send(get("/api/cart"), "not.a.token").andExpect(status().isUnauthorized());
		send(get("/api/cart"), expiredToken()).andExpect(status().isUnauthorized());
	}

	@Test
	void anExpiredLoginCanStillBrowseAndLogInAgain() throws Exception {
		String email = newEmail();
		signup("One", email, PASSWORD);
		send(get("/api/products"), expiredToken()).andExpect(status().isOk());
		send(json(post("/api/auth/login"), """
				{"email": "%s", "password": "%s"}""".formatted(email, PASSWORD)), expiredToken())
			.andExpect(status().isOk());
	}

	@Test
	void onlyTheFrontendIsAllowedByCors() throws Exception {
		mvc.perform(options("/api/cart/items/1/M").header("Origin", "http://localhost:5173")
			.header("Access-Control-Request-Method", "PUT")
			.header("Access-Control-Request-Headers", "authorization,content-type"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
		mvc.perform(options("/api/cart/items/1/M").header("Origin", "http://evil.example")
			.header("Access-Control-Request-Method", "PUT")).andExpect(status().isForbidden());
	}

	// Cart

	@Test
	void addChangeAndRemoveCartItems() throws Exception {
		String token = newUser();
		send(get("/api/cart"), token).andExpect(jsonPath("$.items", hasSize(0))).andExpect(jsonPath("$.count").value(0));
		add(token, 1, 1);
		add(token, 1, 2);
		add(token, 2, 1).andExpect(jsonPath("$.items", hasSize(2)))
			.andExpect(jsonPath("$.items[0].quantity").value(3))
			.andExpect(jsonPath("$.items[0].line_total").value(150.00))
			.andExpect(jsonPath("$.count").value(4))
			.andExpect(jsonPath("$.total").value(235.00));
		setQuantity(token, 1, 1).andExpect(jsonPath("$.total").value(135.00));
		setQuantity(token, 1, 0).andExpect(jsonPath("$.items", hasSize(1)));
		send(delete("/api/cart/items/2/M"), token).andExpect(jsonPath("$.items", hasSize(0)));
		send(delete("/api/cart/items/2/M"), token).andExpect(status().isOk());
	}

	@Test
	void quantityDefaultsToOne() throws Exception {
		send(json(post("/api/cart/items"), "{\"product_id\": 5, \"size\": \"L\"}"), newUser())
			.andExpect(jsonPath("$.items[0].quantity").value(1));
	}

	@Test
	void badCartRequestsAreRefused() throws Exception {
		String token = newUser();
		add(token, 999, 1).andExpect(status().isNotFound());
		add(token, 1, 0).andExpect(status().isBadRequest());
		add(token, 1, -5).andExpect(status().isBadRequest());
		add(token, 1, 100).andExpect(status().isBadRequest());
		add(token, 1, 99).andExpect(status().isOk());
		add(token, 1, 1).andExpect(status().isBadRequest());
		setQuantity(token, 1, -1).andExpect(status().isBadRequest());
		setQuantity(token, 7, 1).andExpect(status().isNotFound());
		send(get("/api/cart"), token).andExpect(jsonPath("$.count").value(99));
	}

	@Test
	void eachSizeIsItsOwnLine() throws Exception {
		String token = newUser();
		add(token, 1, "S", 1);
		add(token, 1, "XL", 2);
		add(token, 1, "S", 1).andExpect(jsonPath("$.items", hasSize(2)))
			.andExpect(jsonPath("$.items[0].size").value("S"))
			.andExpect(jsonPath("$.items[0].quantity").value(2))
			.andExpect(jsonPath("$.items[1].size").value("XL"));
		send(delete("/api/cart/items/1/S"), token).andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].size").value("XL"));
		checkout(token).andExpect(status().isCreated())
			.andExpect(jsonPath("$.items[0].size").value("XL"))
			.andExpect(jsonPath("$.items[0].quantity").value(2));
	}

	@Test
	void aRealSizeIsRequired() throws Exception {
		String token = newUser();
		for (String body : List.of("{\"product_id\": 1}", "{\"product_id\": 1, \"size\": \"\"}",
				"{\"product_id\": 1, \"size\": \"HUGE\"}", "{\"product_id\": 1, \"size\": \"m\"}")) {
			send(json(post("/api/cart/items"), body), token).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Please choose a size"));
		}
	}

	@Test
	void cartsAreSeparate() throws Exception {
		String one = newUser();
		String two = newUser();
		add(one, 1, 1);
		send(get("/api/cart"), two).andExpect(jsonPath("$.items", hasSize(0)));
	}

	// Orders

	@Test
	void checkoutMakesAnOrderAndEmptiesTheCart() throws Exception {
		String token = newUser();
		add(token, 1, 2);
		add(token, 36, 1);
		int id = id(checkout(token).andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("PLACED"))
			.andExpect(jsonPath("$.total").value(185.00))
			.andExpect(jsonPath("$.items", hasSize(2))));
		send(get("/api/cart"), token).andExpect(jsonPath("$.items", hasSize(0)));
		send(get("/api/orders/" + id), token).andExpect(jsonPath("$.items[0].product_id").value(1))
			.andExpect(jsonPath("$.items[0].unit_price").value(50.00))
			.andExpect(jsonPath("$.items[0].line_total").value(100.00))
			.andExpect(jsonPath("$.items[1].quantity").value(1));
	}

	@Test
	void anEmptyCartCannotBeCheckedOut() throws Exception {
		checkout(newUser()).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Your cart is empty"));
	}

	@Test
	void newestOrderComesFirst() throws Exception {
		String token = newUser();
		int first = order(token);
		int second = order(token);
		send(get("/api/orders"), token).andExpect(jsonPath("$[*].id", is(List.of(second, first))));
	}

	@Test
	void ordersOfOthersCannotBeSeenOrCancelled() throws Exception {
		int id = order(newUser());
		String other = newUser();
		send(get("/api/orders/" + id), other).andExpect(status().isNotFound());
		send(post("/api/orders/" + id + "/cancel"), other).andExpect(status().isNotFound());
		send(get("/api/orders"), other).andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void onlyAPlacedOrderCanBeCancelled() throws Exception {
		String token = newUser();
		int id = order(token);
		send(post("/api/orders/" + id + "/cancel"), token).andExpect(jsonPath("$.status").value("CANCELLED"));
		send(post("/api/orders/" + id + "/cancel"), token).andExpect(status().isConflict());

		int shippedId = order(token);
		Order shipped = orders.findById((long) shippedId).orElseThrow();
		shipped.setStatus(OrderStatus.SHIPPED);
		orders.save(shipped);
		send(post("/api/orders/" + shippedId + "/cancel"), token).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("This order can't be cancelled: it is already shipped"));
		send(get("/api/orders/" + shippedId), token).andExpect(jsonPath("$.status").value("SHIPPED"));
	}

	// Demo money

	@Test
	void everyNewAccountGetsDemoMoney() throws Exception {
		signup("Priya", newEmail(), PASSWORD).andExpect(jsonPath("$.user.balance").value(1000.00));
	}

	@Test
	void checkoutTakesTheMoneyAndCancellingGivesItBackOnce() throws Exception {
		String token = newUser();
		add(token, 1, 2);
		add(token, 36, 1);
		int id = id(checkout(token).andExpect(jsonPath("$.paid").value(185.00))
			.andExpect(jsonPath("$.refunded").value(0)));
		balance(token, 815.00);
		send(post("/api/orders/" + id + "/cancel"), token).andExpect(jsonPath("$.refunded").value(185.00));
		balance(token, 1000.00);
		send(post("/api/orders/" + id + "/cancel"), token).andExpect(status().isConflict());
		balance(token, 1000.00);
		send(get("/api/orders/" + id), token).andExpect(jsonPath("$.refunded").value(185.00));
	}

	@Test
	void anOrderThatCostsTooMuchChangesNothing() throws Exception {
		String token = newUser();
		add(token, 1, 20);
		add(token, 2, 1);
		checkout(token).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Not enough demo money: this order costs $1085 and you have $1000"));
		send(get("/api/cart"), token).andExpect(jsonPath("$.count").value(21));
		send(get("/api/orders"), token).andExpect(jsonPath("$", hasSize(0)));
		balance(token, 1000.00);

		send(delete("/api/cart/items/2/M"), token);
		checkout(token).andExpect(status().isCreated());
		balance(token, 0);
	}

	@Test
	void ordersFromBeforeDemoMoneyAreNotRefunded() throws Exception {
		String token = newUser();
		int id = order(token);
		jdbc.update("UPDATE orders SET paid = 0 WHERE id = ?", id);
		send(post("/api/orders/" + id + "/cancel"), token).andExpect(jsonPath("$.status").value("CANCELLED"))
			.andExpect(jsonPath("$.refunded").value(0));
		balance(token, 950.00);
	}

	// Promo codes

	@Test
	void anyoneCanCheckAPromoCode() throws Exception {
		promo("EXPRESS10").andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value("EXPRESS10"))
			.andExpect(jsonPath("$.percent").value(10));
		promo(" express20 ").andExpect(jsonPath("$.code").value("EXPRESS20")).andExpect(jsonPath("$.percent").value(20));
		for (String wrong : List.of("EXPRESS30", "EXPRESS1", "EXPRESS 10", "", "10%/x")) {
			promo(wrong).andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Invalid promo code"));
		}
	}

	@Test
	void aPromoCodeLowersWhatIsPaidAndRefunded() throws Exception {
		String token = newUser();
		add(token, 1, 2);
		add(token, 36, 1);
		int id = id(checkout(token, "express10").andExpect(status().isCreated())
			.andExpect(jsonPath("$.promo_code").value("EXPRESS10"))
			.andExpect(jsonPath("$.discount").value(18.50))
			.andExpect(jsonPath("$.total").value(166.50))
			.andExpect(jsonPath("$.paid").value(166.50)));
		balance(token, 833.50);
		send(post("/api/orders/" + id + "/cancel"), token).andExpect(jsonPath("$.refunded").value(166.50));
		balance(token, 1000.00);

		add(token, 1, 1);
		checkout(token, "EXPRESS20").andExpect(jsonPath("$.discount").value(10.00))
			.andExpect(jsonPath("$.total").value(40.00));
		balance(token, 960.00);
	}

	@Test
	void anInvalidPromoCodeStopsTheCheckout() throws Exception {
		String token = newUser();
		add(token, 1, 1);
		checkout(token, "EXPRESS99").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Invalid promo code"));
		send(get("/api/cart"), token).andExpect(jsonPath("$.count").value(1));
		balance(token, 1000.00);
		checkout(token).andExpect(jsonPath("$.discount").value(0)).andExpect(jsonPath("$.promo_code").isEmpty());
	}

	@Test
	void aPromoCodeCanMakeAnOrderAffordable() throws Exception {
		String token = newUser();
		add(token, 1, 25);
		checkout(token, "EXPRESS10").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Not enough demo money: this order costs $1125 and you have $1000"));
		checkout(token, "EXPRESS20").andExpect(status().isCreated());
		balance(token, 0);
	}

	// Shipping

	@Test
	void ordersShipAndArriveByThemselves() throws Exception {
		String token = newUser();
		int id = order(token);
		shipping.moveOrders();
		send(get("/api/orders/" + id), token).andExpect(jsonPath("$.status").value("PLACED"))
			.andExpect(jsonPath("$.shipped_at").isEmpty());

		longAgo("created_at", id);
		shipping.moveOrders();
		shipping.moveOrders();
		send(get("/api/orders/" + id), token).andExpect(jsonPath("$.status").value("SHIPPED"))
			.andExpect(jsonPath("$.shipped_at").isNotEmpty())
			.andExpect(jsonPath("$.delivered_at").isEmpty());
		send(post("/api/orders/" + id + "/cancel"), token).andExpect(status().isConflict());

		longAgo("shipped_at", id);
		shipping.moveOrders();
		send(get("/api/orders/" + id), token).andExpect(jsonPath("$.status").value("DELIVERED"))
			.andExpect(jsonPath("$.delivered_at").isNotEmpty());
		balance(token, 950.00);
	}

	@Test
	void aCancelledOrderNeverShips() throws Exception {
		String token = newUser();
		int id = order(token);
		send(post("/api/orders/" + id + "/cancel"), token).andExpect(status().isOk());
		longAgo("created_at", id);
		shipping.moveOrders();
		send(get("/api/orders/" + id), token).andExpect(jsonPath("$.status").value("CANCELLED"));
	}

	@Test
	void anOrderIsEitherShippedOrCancelledNeverBoth() throws Exception {
		String token = newUser();
		for (int i = 0; i < 15; i++) {
			int id = order(token);
			longAgo("created_at", id);
			double before = JsonPath.read(send(get("/api/auth/me"), token).andReturn().getResponse().getContentAsString(),
					"$.balance");
			AtomicInteger turn = new AtomicInteger();
			List<Integer> results = atTheSameTime(4, () -> {
				if (turn.getAndIncrement() % 2 == 0) {
					shipping.moveOrders();
					return 0;
				}
				return send(post("/api/orders/" + id + "/cancel"), token).andReturn().getResponse().getStatus();
			});
			boolean cancelled = results.contains(200);
			send(get("/api/orders/" + id), token)
				.andExpect(jsonPath("$.status").value(cancelled ? "CANCELLED" : "SHIPPED"))
				.andExpect(jsonPath("$.shipped_at").value(cancelled ? nullValue() : notNullValue()));
			balance(token, cancelled ? before + 50 : before);
		}
	}

	// Invoices

	@Test
	void theInvoiceIsMadeInTheBackgroundAfterCheckout() throws Exception {
		String token = newUser();
		add(token, 1, "XL", 2);
		int id = id(checkout(token, "EXPRESS10").andExpect(status().isCreated()));
		for (int i = 0; i < 100 && savedInvoices(id) == 0; i++) {
			Thread.sleep(50);
		}
		assertThat(savedInvoices(id)).isEqualTo(1);

		byte[] pdf = send(get("/api/orders/" + id + "/invoice"), token).andExpect(status().isOk())
			.andExpect(content().contentType(MediaType.APPLICATION_PDF))
			.andExpect(header().string("Content-Disposition", containsString("expressmart-invoice-" + id + ".pdf")))
			.andReturn()
			.getResponse()
			.getContentAsByteArray();
		assertThat(new PdfTextExtractor(new PdfReader(pdf)).getTextFromPage(1)).contains("order #" + id,
				"Navy Faux Fur Zip-Up Jacket", "XL", "$100.00", "EXPRESS10", "-$10.00", "$90.00");
	}

	@Test
	void anInvoiceThatIsMissingIsMadeWhenAskedFor() throws Exception {
		String token = newUser();
		int id = order(token);
		for (int i = 0; i < 100 && savedInvoices(id) == 0; i++) {
			Thread.sleep(50);
		}
		jdbc.update("DELETE FROM invoices WHERE order_id = ?", id);
		assertThat(atTheSameTime(6,
				() -> send(get("/api/orders/" + id + "/invoice"), token).andReturn().getResponse().getStatus()))
			.containsOnly(200);
		assertThat(savedInvoices(id)).isEqualTo(1);
	}

	@Test
	void invoicesOfOthersCannotBeSeen() throws Exception {
		int id = order(newUser());
		send(get("/api/orders/" + id + "/invoice"), newUser()).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.detail").value("Order not found"));
		mvc.perform(get("/api/orders/" + id + "/invoice")).andExpect(status().isUnauthorized());
	}

	// Several requests at the same moment

	@Test
	void cancellingManyTimesAtOnceRefundsOnce() throws Exception {
		String token = newUser();
		int id = order(token);
		order(token);
		assertThat(atTheSameTime(8,
				() -> send(post("/api/orders/" + id + "/cancel"), token).andReturn().getResponse().getStatus()))
			.containsOnlyOnce(200)
			.containsOnly(200, 409);
		balance(token, 950.00);
	}

	@Test
	void clickingCheckoutManyTimesMakesOneOrder() throws Exception {
		String token = newUser();
		add(token, 1, 1);
		List<Integer> statuses = atTheSameTime(8, () -> checkout(token).andReturn().getResponse().getStatus());
		assertThat(statuses).containsOnlyOnce(201).containsOnly(201, 400);
		send(get("/api/orders"), token).andExpect(jsonPath("$", hasSize(1)));
		balance(token, 950.00);
	}

	@Test
	void addingManyTimesAtOnceLosesNothing() throws Exception {
		String token = newUser();
		assertThat(atTheSameTime(8, () -> add(token, 3, 1).andReturn().getResponse().getStatus())).containsOnly(200);
		send(get("/api/cart"), token).andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.count").value(8));
	}

	@Test
	void signingUpManyTimesAtOnceMakesOneAccount() throws Exception {
		String email = newEmail();
		assertThat(atTheSameTime(6, () -> signup("One", email, PASSWORD).andReturn().getResponse().getStatus()))
			.containsOnlyOnce(201)
			.containsOnly(201, 409);
	}

	// Helpers

	private static <T> List<T> atTheSameTime(int times, Callable<T> task) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(times);
		try {
			List<T> results = new ArrayList<>();
			for (Future<T> result : pool.invokeAll(Collections.nCopies(times, task))) {
				results.add(result.get());
			}
			return results;
		}
		finally {
			pool.shutdown();
		}
	}

	private static String newEmail() {
		return UUID.randomUUID() + "@example.com";
	}

	private String newUser() throws Exception {
		return token(signup("Test", newEmail(), PASSWORD).andExpect(status().isCreated()));
	}

	private String expiredToken() {
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.subject("1")
			.issuedAt(Instant.now().minusSeconds(7200))
			.expiresAt(Instant.now().minusSeconds(3600))
			.build();
		return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
			.getTokenValue();
	}

	private ResultActions signup(String name, String email, String password) throws Exception {
		return mvc.perform(json(post("/api/auth/signup"), """
				{"name": "%s", "email": "%s", "password": "%s"}""".formatted(name, email, password)));
	}

	private ResultActions login(String email, String password) throws Exception {
		return mvc.perform(json(post("/api/auth/login"), """
				{"email": "%s", "password": "%s"}""".formatted(email, password)));
	}

	private ResultActions add(String token, int productId, int quantity) throws Exception {
		return add(token, productId, "M", quantity);
	}

	private ResultActions add(String token, int productId, String size, int quantity) throws Exception {
		return send(json(post("/api/cart/items"), """
				{"product_id": %d, "size": "%s", "quantity": %d}""".formatted(productId, size, quantity)), token);
	}

	private ResultActions setQuantity(String token, int productId, int quantity) throws Exception {
		return send(json(put("/api/cart/items/" + productId + "/M"), "{\"quantity\": %d}".formatted(quantity)), token);
	}

	private ResultActions checkout(String token) throws Exception {
		return send(post("/api/orders"), token);
	}

	private ResultActions checkout(String token, String promoCode) throws Exception {
		return send(json(post("/api/orders"), "{\"promo_code\": \"%s\"}".formatted(promoCode)), token);
	}

	private ResultActions promo(String code) throws Exception {
		return mvc.perform(get("/api/promo-codes/check").param("code", code));
	}

	private void balance(String token, double expected) throws Exception {
		send(get("/api/auth/me"), token).andExpect(jsonPath("$.balance").value(expected));
	}

	private int order(String token) throws Exception {
		add(token, 1, 1);
		return id(checkout(token).andExpect(status().isCreated()));
	}

	private void longAgo(String column, int orderId) {
		jdbc.update("UPDATE orders SET " + column + " = ? WHERE id = ?",
				Timestamp.from(Instant.now().minus(Duration.ofDays(2))), orderId);
	}

	private int savedInvoices(int orderId) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM invoices WHERE order_id = ?", Integer.class, orderId);
	}

	private ResultActions send(MockHttpServletRequestBuilder request, String token) throws Exception {
		return mvc.perform(request.header("Authorization", "Bearer " + token));
	}

	private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private static String token(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.token");
	}

	private static int id(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
	}

}
