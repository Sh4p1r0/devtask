package com.devtask.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.devtask.security.JwtTokenService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.util.Assert;

@Configuration(proxyBeanMethods = false)
public class JwtConfig {

	@Bean
	public SecretKey jwtKey(@Value("${app.jwt.secret}") String secret) {
		byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
		Assert.isTrue(!secret.isBlank() && bytes.length >= 32,
				"JWT_SECRET es obligatorio y debe tener al menos 32 bytes UTF-8");
		return new SecretKeySpec(bytes, "HmacSHA256");
	}

	@Bean
	public JwtEncoder jwtEncoder(SecretKey key) {
		return NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
	}

	@Bean
	public JwtDecoder jwtDecoder(SecretKey key) {
		var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
		var converter = MappedJwtClaimSetConverter.withDefaults(Map.of());
		decoder.setClaimSetConverter(claims -> {
			// El conversor estándar infiere iat a partir de exp si falta en el JWT.
			Assert.notNull(claims.get("iat"), "Falta iat");
			return converter.convert(claims);
		});
		var timestamps = new JwtTimestampValidator(Duration.ZERO);
		timestamps.setAllowEmptyExpiryClaim(false);
		decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(List.of(
				timestamps, new JwtIssuerValidator(JwtTokenService.ISSUER),
				new JwtClaimValidator<String>("sub", JwtConfig::isUuid),
				new JwtClaimValidator<Object>("email", value -> value instanceof String email && !email.isBlank()))));
		return decoder;
	}

	@Bean
	public JwtTokenService jwtTokenService(JwtEncoder encoder, @Value("${app.jwt.expiration-minutes}") int minutes) {
		Assert.isTrue(minutes > 0 && minutes <= 1440, "JWT_EXPIRATION_MINUTES debe estar entre 1 y 1440");
		return new JwtTokenService(encoder, Duration.ofMinutes(minutes));
	}

	private static boolean isUuid(String subject) {
		try {
			return subject != null && UUID.fromString(subject).toString().equalsIgnoreCase(subject);
		}
		catch (IllegalArgumentException invalidSubject) {
			return false;
		}
	}

}
