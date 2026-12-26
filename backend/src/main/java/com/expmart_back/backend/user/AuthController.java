package com.expmart_back.backend.user;

import com.expmart_back.backend.common.UserId;
import com.expmart_back.backend.user.AuthService.Session;
import com.expmart_back.backend.user.AuthService.UserView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
class AuthController {

	private final AuthService auth;

	@PostMapping("/signup")
	@ResponseStatus(HttpStatus.CREATED)
	Session signup(@Valid @RequestBody SignupRequest request) {
		return auth.signup(request.name(), request.email(), request.password());
	}

	@PostMapping("/login")
	Session login(@Valid @RequestBody LoginRequest request) {
		return auth.login(request.email(), request.password());
	}

	@GetMapping("/me")
	UserView me(@UserId Long userId) {
		return auth.find(userId);
	}

	record SignupRequest(
			@NotBlank(message = "Name is required") @Size(max = 100, message = "Name is too long") String name,
			@NotBlank(message = "Email is required") @Email(message = "Enter a valid email address")
			@Size(max = 254, message = "Email is too long") String email,
			@NotNull(message = "Password is required")
			@Size(min = 8, message = "Password must have at least 8 characters") String password) {
	}

	record LoginRequest(@NotBlank(message = "Email is required") String email,
			@NotBlank(message = "Password is required") String password) {
	}

}
