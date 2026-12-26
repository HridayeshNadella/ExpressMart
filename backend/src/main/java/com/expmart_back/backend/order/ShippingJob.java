package com.expmart_back.backend.order;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.expmart_back.backend.order.OrderRepository.OrderKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Moves orders from placed to shipped to delivered, on its own thread. There is no real parcel: an order
 * simply moves on after some time. The times are in application.properties.
 */
@Component
public class ShippingJob {

	private static final Logger log = LoggerFactory.getLogger(ShippingJob.class);

	private final OrderRepository orders;
	private final OrderService orderService;
	private final Duration shipAfter;
	private final Duration deliverAfter;

	ShippingJob(OrderRepository orders, OrderService orderService,
			@Value("${app.shipping.ship-after}") Duration shipAfter,
			@Value("${app.shipping.deliver-after}") Duration deliverAfter) {
		this.orders = orders;
		this.orderService = orderService;
		this.shipAfter = shipAfter;
		this.deliverAfter = deliverAfter;
	}

	/** The next round starts only after this one has finished, so two rounds never overlap. */
	@Scheduled(initialDelayString = "${app.shipping.check-every}", fixedDelayString = "${app.shipping.check-every}")
	public void moveOrders() {
		Instant now = Instant.now();
		move(orders.findTop100ByStatusAndShippedAtBeforeOrderById(OrderStatus.SHIPPED, now.minus(deliverAfter)),
				OrderStatus.SHIPPED);
		move(orders.findTop100ByStatusAndCreatedAtBeforeOrderById(OrderStatus.PLACED, now.minus(shipAfter)),
				OrderStatus.PLACED);
	}

	/** Each order is its own transaction, so a problem with one doesn't stop the others. */
	private void move(List<OrderKey> due, OrderStatus from) {
		for (OrderKey order : due) {
			try {
				if (orderService.moveOn(order.getUserId(), order.getId(), from)) {
					log.info("Order {} is {}", order.getId(), from == OrderStatus.PLACED ? "shipped" : "delivered");
				}
			}
			catch (RuntimeException ex) {
				log.error("Order {} could not be moved on", order.getId(), ex);
			}
		}
	}

}
