package com.devtask.service;

import java.nio.charset.StandardCharsets;

import com.devtask.dto.AuthResponse;
import com.devtask.dto.LoginRequest;
import com.devtask.security.CustomUserDetailsService.Principal;
import com.devtask.security.JwtTokenService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

	private final AuthenticationManager authenticationManager;
	private final JwtTokenService tokens;

	public AuthService(AuthenticationManager authenticationManager, JwtTokenService tokens) {
		this.authenticationManager = authenticationManager;
		this.tokens = tokens;
	}

	public AuthResponse login(LoginRequest request) {
		if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new BadCredentialsException("Credenciales inválidas");
		}
		var credentials = UsernamePasswordAuthenticationToken.unauthenticated(request.email(), request.password());
		var authentication = authenticationManager.authenticate(credentials);
		var principal = (Principal) authentication.getPrincipal();
		return tokens.issue(principal.id(), principal.getUsername());
	}

}
