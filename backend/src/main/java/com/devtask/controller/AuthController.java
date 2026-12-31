package com.devtask.controller;

import com.devtask.dto.RegisterRequest;
import com.devtask.dto.UserResponse;
import com.devtask.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

	private final UserService users;

	public AuthController(UserService users) {
		this.users = users;
	}

	@PostMapping("/api/v1/auth/register")
	@ResponseStatus(HttpStatus.CREATED)
	public UserResponse register(@Valid @RequestBody RegisterRequest request) {
		return users.register(request);
	}

}
