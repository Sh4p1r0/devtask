package com.devtask.security;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.devtask.dto.AuthResponse;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

public class JwtTokenService {

	public static final String ISSUER = "devtask";

	private final JwtEncoder encoder;
	private final Duration lifetime;

	public JwtTokenService(JwtEncoder encoder, Duration lifetime) {
		this.encoder = encoder;
		this.lifetime = lifetime;
	}

	public AuthResponse issue(UUID userId, String email) {
		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		var header = JwsHeader.with(MacAlgorithm.HS256).build();
		var claims = JwtClaimsSet.builder()
			.subject(userId.toString())
			.claim("email", email)
			.issuer(ISSUER)
			.issuedAt(now)
			.expiresAt(now.plus(lifetime))
			.build();
		String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new AuthResponse(token, "Bearer", lifetime.toSeconds());
	}

}
