package com.expmart_back.backend.user;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

	public static final BigDecimal STARTING_BALANCE = new BigDecimal("1000.00");

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	private String name;
	private String email;
	private String passwordHash;
	private Instant createdAt;
	/** Demo money, not real money. Only change it while holding the lock from UserRepository.lockById. */
	private BigDecimal balance;

	public User(String name, String email, String passwordHash) {
		this.name = name;
		this.email = email;
		this.passwordHash = passwordHash;
		this.createdAt = Instant.now();
		this.balance = STARTING_BALANCE;
	}

	public boolean canPay(BigDecimal amount) {
		return balance.compareTo(amount) >= 0;
	}

	public void pay(BigDecimal amount) {
		if (!canPay(amount)) {
			throw new IllegalStateException("Not enough demo money");
		}
		balance = balance.subtract(amount);
	}

	public void refund(BigDecimal amount) {
		balance = balance.add(amount);
	}

}
