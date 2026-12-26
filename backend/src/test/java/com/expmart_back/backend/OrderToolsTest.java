package com.expmart_back.backend;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.expmart_back.backend.order.Order;
import com.expmart_back.backend.order.OrderRepository;
import com.expmart_back.backend.order.OrderStatus;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

/** Uses the order tools the way an assistant does: with an MCP client, over HTTP. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class OrderToolsTest {

	@LocalServerPort
	int port;

	@Autowired
	OrderRepository orders;

	private final List<McpSyncClient> clients = new ArrayList<>();

	private RestClient api;

	@BeforeEach
	void setUp() {
		api = RestClient.create("http://localhost:" + port);
	}

	@AfterEach
	void closeClients() {
		clients.forEach(McpSyncClient::close);
	}

	@Test
	void onlyTheCancelToolIsMarkedAsChangingSomething() {
		List<Tool> tools = connect(newUser()).listTools().tools();
		assertThat(tools).extracting(Tool::name)
			.containsExactlyInAnyOrder("find_orders", "get_order", "cancel_order");
		assertThat(tools).allSatisfy((tool) -> {
			assertThat(tool.annotations().readOnlyHint()).isEqualTo(!tool.name().equals("cancel_order"));
			assertThat(tool.outputSchema()).isNotEmpty();
		});
		// The customer comes from the login, so no tool may ask for one.
		assertThat(inputs(tools, "find_orders")).containsOnlyKeys("status", "product");
		assertThat(inputs(tools, "get_order")).containsOnlyKeys("orderId");
		assertThat(inputs(tools, "cancel_order")).containsOnlyKeys("orderId");
	}

	@Test
	void findsTheCustomersOrdersNewestFirst() {
		String token = newUser();
		int first = order(token, 1, "S");
		int second = order(token, 14, "XL");
		Map<String, Object> found = data(call(connect(token), "find_orders", Map.of()));
		assertThat(found).containsEntry("totalFound", 2);
		assertThat(ids(found)).containsExactly(second, first);
	}

	@Test
	void ordersCanBeFilteredByStatusAndProduct() {
		String token = newUser();
		int blouse = order(token, 9, "S");
		int jacket = order(token, 14, "XL");
		setStatus(jacket, OrderStatus.SHIPPED);
		McpSyncClient client = connect(token);
		assertThat(ids(data(call(client, "find_orders", Map.of("status", "SHIPPED"))))).containsExactly(jacket);
		assertThat(ids(data(call(client, "find_orders", Map.of("product", " BLOUSE "))))).containsExactly(blouse);
		assertThat(ids(data(call(client, "find_orders", Map.of("product", "blouse", "status", "SHIPPED"))))).isEmpty();
	}

	@Test
	void onlyTheLatestTwentyAreListedButAllAreCounted() {
		String token = newUser();
		for (int i = 0; i < 21; i++) {
			// Cancelled again right away, so the demo money lasts.
			post("/api/orders/" + order(token, 1, "M") + "/cancel", token, Map.of());
		}
		Map<String, Object> found = data(call(connect(token), "find_orders", Map.of()));
		assertThat(found).containsEntry("totalFound", 21);
		assertThat(ids(found)).hasSize(20);
	}

	@Test
	void getsOneOrder() {
		String token = newUser();
		int id = order(token, 14, "XL");
		McpSyncClient client = connect(token);
		Map<String, Object> order = data(call(client, "get_order", Map.of("orderId", id)));
		assertThat(order).containsEntry("orderId", id)
			.containsEntry("status", "PLACED")
			.containsEntry("promoCode", "none")
			.containsEntry("shippedAt", "not yet")
			.containsEntry("canBeCancelled", true);
		assertThat(order.get("placedAt").toString()).startsWith("20").endsWith("Z");
		assertThat(((Number) order.get("total")).doubleValue()).isEqualTo(85);
		assertThat(list(order, "items")).singleElement()
			.satisfies((item) -> assertThat(item).containsEntry("size", "XL").containsEntry("quantity", 1)
				.hasEntrySatisfying("productName", (name) -> assertThat(name.toString()).contains("Jacket")));

		setStatus(id, OrderStatus.SHIPPED);
		assertThat(data(call(client, "get_order", Map.of("orderId", id)))).containsEntry("canBeCancelled", false);
	}

	@Test
	void cancelsOnlyAnOrderThatHasNotShipped() {
		String token = newUser();
		int id = order(token, 1, "M");
		McpSyncClient client = connect(token);
		assertThat(data(call(client, "cancel_order", Map.of("orderId", id)))).containsEntry("status", "CANCELLED")
			.containsEntry("canBeCancelled", false)
			.containsEntry("refunded", 50.0);
		assertThat(status(id)).isEqualTo(OrderStatus.CANCELLED);
		assertThat(error(call(client, "cancel_order", Map.of("orderId", id)))).contains("already cancelled");

		int shipped = order(token, 1, "M");
		setStatus(shipped, OrderStatus.SHIPPED);
		assertThat(error(call(client, "cancel_order", Map.of("orderId", shipped)))).contains("already shipped");
		assertThat(status(shipped)).isEqualTo(OrderStatus.SHIPPED);
	}

	@Test
	void ordersOfOthersLookLikeTheyDoNotExist() {
		int id = order(newUser(), 1, "M");
		McpSyncClient other = connect(newUser());
		String othersOrder = error(call(other, "get_order", Map.of("orderId", id)));
		assertThat(othersOrder).contains("Order not found");
		assertThat(error(call(other, "get_order", Map.of("orderId", 999999)))).isEqualTo(othersOrder);
		assertThat(error(call(other, "cancel_order", Map.of("orderId", id)))).isEqualTo(othersOrder);
		assertThat(status(id)).isEqualTo(OrderStatus.PLACED);
		assertThat(data(call(other, "find_orders", Map.of()))).containsEntry("totalFound", 0);
	}

	@Test
	void badInputIsAnErrorWithoutInternalDetails() {
		McpSyncClient client = connect(newUser());
		for (CallToolResult result : List.of(call(client, "get_order", Map.of()),
				call(client, "get_order", Map.of("orderId", "abc")),
				call(client, "find_orders", Map.of("status", "LOST")))) {
			assertThat(error(result)).doesNotContain("Exception", "com.expmart", "java.");
		}
	}

	@Test
	void theToolsNeedAValidLogin() {
		for (String token : List.of("", "Bearer not.a.token")) {
			int status = api.post()
				.uri("/mcp")
				.header("Authorization", token)
				.contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
				.body("""
						{"jsonrpc": "2.0", "id": 1, "method": "tools/call",
						 "params": {"name": "find_orders", "arguments": {}}}""")
				.exchange((request, response) -> response.getStatusCode().value());
			assertThat(status).isEqualTo(401);
		}
	}

	@Test
	void customersAskingAtTheSameMomentOnlySeeTheirOwn() throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(6);
		try {
			List<Callable<Void>> customers = new ArrayList<>();
			for (int i = 0; i < 6; i++) {
				String token = newUser();
				int id = order(token, 1, "M");
				McpSyncClient client = connect(token);
				customers.add(() -> {
					for (int call = 0; call < 25; call++) {
						assertThat(ids(data(call(client, "find_orders", Map.of())))).containsExactly(id);
					}
					return null;
				});
			}
			for (Future<Void> result : pool.invokeAll(customers)) {
				result.get();
			}
		}
		finally {
			pool.shutdown();
		}
	}

	// Helpers

	private McpSyncClient connect(String token) {
		McpSyncClient client = McpClient.sync(HttpClientStreamableHttpTransport.builder("http://localhost:" + port)
			.httpRequestCustomizer((request, method, uri, body, context) -> request.setHeader("Authorization",
					"Bearer " + token))
			.build()).build();
		clients.add(client);
		client.initialize();
		return client;
	}

	private static CallToolResult call(McpSyncClient client, String tool, Map<String, Object> arguments) {
		return client.callTool(new CallToolRequest(tool, arguments));
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> data(CallToolResult result) {
		assertThat(result.isError()).as("%s", result.content()).isNotEqualTo(true);
		return (Map<String, Object>) result.structuredContent();
	}

	private static String error(CallToolResult result) {
		assertThat(result.isError()).isTrue();
		return ((TextContent) result.content().get(0)).text();
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> list(Map<String, Object> data, String name) {
		return (List<Map<String, Object>>) data.get(name);
	}

	private static List<Integer> ids(Map<String, Object> found) {
		return list(found, "orders").stream().map((order) -> (Integer) order.get("orderId")).toList();
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> inputs(List<Tool> tools, String name) {
		Tool tool = tools.stream().filter((t) -> t.name().equals(name)).findFirst().orElseThrow();
		return (Map<String, Object>) tool.inputSchema().get("properties");
	}

	private String newUser() {
		return post("/api/auth/signup", null, Map.of("name", "Test", "email", UUID.randomUUID() + "@example.com",
				"password", "correct horse")).get("token").toString();
	}

	private int order(String token, int productId, String size) {
		post("/api/cart/items", token, Map.of("product_id", productId, "size", size));
		return (int) post("/api/orders", token, Map.of()).get("id");
	}

	private OrderStatus status(int orderId) {
		return orders.findById((long) orderId).orElseThrow().getStatus();
	}

	private void setStatus(int orderId, OrderStatus status) {
		Order order = orders.findById((long) orderId).orElseThrow();
		order.setStatus(status);
		orders.save(order);
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> post(String path, String token, Map<String, ?> body) {
		return api.post().uri(path).headers((headers) -> {
			if (token != null) {
				headers.setBearerAuth(token);
			}
		}).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(Map.class);
	}

}
