package com.devtask;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

final class JwtFixtures {

	private JwtFixtures() {
	}

	static JWTClaimsSet.Builder claims(UUID id) {
		Instant now = Instant.now();
		return new JWTClaimsSet.Builder().subject(id.toString()).issuer("devtask")
			.claim("email", "ana@example.com").issueTime(Date.from(now.minusSeconds(120)))
			.expirationTime(Date.from(now.plusSeconds(120)));
	}

	static String sign(JWTClaimsSet.Builder claims, String secret, JWSAlgorithm algorithm) throws JOSEException {
		var token = new SignedJWT(new JWSHeader(algorithm), claims.build());
		token.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
		return token.serialize();
	}

	static String tamper(String token) {
		int start = token.lastIndexOf('.') + 1;
		return token.substring(0, start) + (token.charAt(start) == 'A' ? 'B' : 'A') + token.substring(start + 1);
	}

}
