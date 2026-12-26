package com.expmart_back.backend.user;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

	/** BCrypt cannot use more than this. */
	private static final int MAX_PASSWORD_BYTES = 72;

	private final UserRepository users;
	private final PasswordEncoder passwords;
	private final TokenService tokens;
	private final String unusedHash;

	AuthService(UserRepository users, PasswordEncoder passwords, TokenService tokens) {
		this.users = users;
		this.passwords = passwords;
		this.tokens = tokens;
		this.unusedHash = passwords.encode("no account has this password");
	}

	public Session signup(String name, String email, String password) {
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is too long");
		}
		String cleanEmail = clean(email);
		if (users.existsByEmail(cleanEmail)) {
			throw emailTaken();
		}
		try {
			return session(users.saveAndFlush(new User(name.strip(), cleanEmail, passwords.encode(password))));
		}
		catch (DataIntegrityViolationException e) {
			// Someone else signed up with this email between the check and the save.
			throw emailTaken();
		}
	}

	public Session login(String email, String password) {
		User user = users.findByEmail(clean(email)).orElse(null);
		// Always check a password, so the response time doesn't show which emails have accounts.
		boolean matches = passwords.matches(password, user == null ? unusedHash : user.getPasswordHash());
		if (user == null || !matches) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email or password");
		}
		return session(user);
	}

	public UserView find(Long userId) {
		return users.findById(userId).map(UserView::of).orElseThrow(AuthService::accountGone);
	}

	public static ResponseStatusException accountGone() {
		return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in again");
	}

	private Session session(User user) {
		return new Session(tokens.create(user), UserView.of(user));
	}

	private static String clean(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

	private static ResponseStatusException emailTaken() {
		return new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
	}

	public record Session(String token, UserView user) {
	}

	public record UserView(Long id, String name, String email, BigDecimal balance) {

		static UserView of(User user) {
			return new UserView(user.getId(), user.getName(), user.getEmail(), user.getBalance());
		}

	}

}
