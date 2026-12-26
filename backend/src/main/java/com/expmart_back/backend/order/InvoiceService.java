package com.expmart_back.backend.order;

import java.util.Optional;

import com.expmart_back.backend.order.OrderService.OrderPlaced;
import com.expmart_back.backend.user.AuthService;
import com.expmart_back.backend.user.User;
import com.expmart_back.backend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
@RequiredArgsConstructor
class InvoiceService {

	private static final Logger log = LoggerFactory.getLogger(InvoiceService.class);

	private final OrderService orders;
	private final UserRepository users;
	private final JdbcClient jdbc;

	/**
	 * Runs on a background thread once the order is safely saved, so the customer doesn't wait for the PDF. If
	 * it fails, the order is not affected: the invoice is made when the customer asks for it.
	 */
	@Async("applicationTaskExecutor")
	@TransactionalEventListener
	public void onOrderPlaced(OrderPlaced event) {
		get(event.userId(), event.orderId());
		log.info("The invoice of order {} is ready", event.orderId());
	}

	/** The saved invoice. It is made now if there is none yet, such as for orders from before invoices existed. */
	public byte[] get(Long userId, Long orderId) {
		Order order = orders.find(userId, orderId);
		return saved(orderId).orElseGet(() -> make(order));
	}

	private byte[] make(Order order) {
		User user = users.findById(order.getUserId()).orElseThrow(AuthService::accountGone);
		byte[] pdf = InvoicePdf.create(order, user);
		try {
			jdbc.sql("INSERT INTO invoices (order_id, pdf) VALUES (?, ?)").param(order.getId()).param(pdf).update();
			return pdf;
		}
		catch (DuplicateKeyException ex) {
			// Another thread made it at the same moment. Everyone gets that one.
			return saved(order.getId()).orElseThrow();
		}
	}

	private Optional<byte[]> saved(Long orderId) {
		return jdbc.sql("SELECT pdf FROM invoices WHERE order_id = ?")
			.param(orderId)
			.query((row, number) -> row.getBytes("pdf"))
			.optional();
	}

}
