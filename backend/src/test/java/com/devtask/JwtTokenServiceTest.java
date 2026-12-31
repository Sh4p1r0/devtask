package com.devtask;

import static com.devtask.JwtFixtures.claims;
import static com.devtask.JwtFixtures.sign;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import com.devtask.config.JwtConfig;
import com.devtask.security.JwtTokenService;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtTokenServiceTest {

	private static final String KEY = "t".repeat(64);
	private final UUID id = UUID.randomUUID();
	private final JwtConfig config = new JwtConfig();
	private final JwtDecoder decoder = config.jwtDecoder(config.jwtKey(KEY));

	@Test
	void issuesOnlyContractClaimsWithHs256AndRedactsTokenInToString() {
		var encoder = config.jwtEncoder(config.jwtKey(KEY));
		var service = new JwtTokenService(encoder, Duration.ofMinutes(60));
		Instant before = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
		var response = service.issue(id, "ana@example.com");
		assertThat(response.tokenType()).isEqualTo("Bearer");
		assertThat(response.expiresIn()).isEqualTo(3600);
		assertThat(response.toString().contains(response.accessToken())).isFalse();

		var jwt = decoder.decode(response.accessToken());
		assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
		assertThat(jwt.getClaims()).containsOnlyKeys("sub", "email", "iss", "iat", "exp")
			.containsEntry("iss", "devtask").containsEntry("email", "ana@example.com");
		assertThat(jwt.getSubject()).isEqualTo(id.toString());
		assertThat(jwt.getIssuedAt()).isBetween(before, Instant.now());
		assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(3600));
	}

	@Test
	void rejectsEvenRecentlyExpiredTokens() throws Exception {
		reject(claims(id).expirationTime(Date.from(Instant.now().minusSeconds(1))));
	}

	@Test
	void rejectsMissingRequiredClaims() throws Exception {
		for (String name : new String[] {"exp", "iat", "iss", "email", "sub"}) {
			reject(claims(id).claim(name, null));
		}
	}

	@Test
	void rejectsNonCanonicalOrInvalidUuid() throws Exception {
		reject(claims(id).subject("1-2-3-4-5"));
		reject(claims(id).subject("invalid"));
	}

	@Test
	void rejectsWrongIssuer() throws Exception {
		reject(claims(id).issuer("other"));
	}

	@Test
	void rejectsTamperingAndDifferentKey() throws Exception {
		String token = sign(claims(id), KEY, JWSAlgorithm.HS256);
		assertThat(decoder.decode(token).getSubject()).isEqualTo(id.toString());
		reject(JwtFixtures.tamper(token));
		reject(sign(claims(id), "y".repeat(64), JWSAlgorithm.HS256));
	}

	@Test
	void rejectsUnsignedAndOtherMacAlgorithmsEvenWithSameKey() throws Exception {
		reject(new PlainJWT(claims(id).build()).serialize());
		reject(sign(claims(id), KEY, JWSAlgorithm.HS512));
	}

	private void reject(JWTClaimsSet.Builder claims) throws Exception {
		reject(sign(claims, KEY, JWSAlgorithm.HS256));
	}

	private void reject(String token) {
		assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
	}

}
