package com.devtask.controller;

import java.util.UUID;

import com.devtask.dto.AuthResponse;
import com.devtask.dto.LoginRequest;
import com.devtask.dto.RegisterRequest;
import com.devtask.dto.UserResponse;
import com.devtask.service.AuthService;
import com.devtask.service.UserService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

	private final UserService users;
	private final AuthService auth;

	public AuthController(UserService users, AuthService auth) {
		this.users = users;
		this.auth = auth;
	}

	@PostMapping("/api/v1/auth/register")
	@ResponseStatus(HttpStatus.CREATED)
	public UserResponse register(@Valid @RequestBody RegisterRequest request) {
		return users.register(request);
	}

	@PostMapping("/api/v1/auth/login")
	public AuthResponse login(@Valid @RequestBody LoginRequest request) {
		return auth.login(request);
	}

	@GetMapping("/api/v1/auth/me")
	@SecurityRequirement(name = "bearerAuth")
	public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
		return users.profile(UUID.fromString(jwt.getSubject()));
	}

}
