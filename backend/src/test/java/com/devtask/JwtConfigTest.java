package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import com.devtask.config.JwtConfig;
import com.devtask.security.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class JwtConfigTest {

	@Test
	void failsOnMissingBlankOrShortSecretAtStartup() {
		reject(new MockEnvironment());
		for (String secret : new String[] {"", " ".repeat(32), "a".repeat(31), "ñ".repeat(15) + "a"}) {
			reject(new MockEnvironment().withProperty("JWT_SECRET", secret));
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"0", "-1", "1.5", "invalid", "1441", "2147483648"})
	void failsAtStartupForInvalidLifetime(String minutes) {
		reject(new MockEnvironment().withProperty("JWT_SECRET", "a".repeat(32))
			.withProperty("JWT_EXPIRATION_MINUTES", minutes));
	}

	@Test
	void acceptsExactly32Utf8BytesAndDefaultsToOneHour() {
		assertLifetime(new MockEnvironment().withProperty("JWT_SECRET", "ñ".repeat(16)), 3600);
	}

	@Test
	void usesConfiguredMinutesForBothTokenAndResponse() {
		assertLifetime(new MockEnvironment().withProperty("JWT_SECRET", "a".repeat(32))
			.withProperty("JWT_EXPIRATION_MINUTES", "7"), 420);
		assertLifetime(new MockEnvironment().withProperty("JWT_SECRET", "a".repeat(32))
			.withProperty("JWT_EXPIRATION_MINUTES", "1440"), 86400);
	}

	private void reject(MockEnvironment environment) {
		try (var context = context(environment)) {
			assertThatThrownBy(context::refresh).isInstanceOf(BeanCreationException.class);
		}
	}

	private void assertLifetime(MockEnvironment environment, long seconds) {
		try (var context = context(environment)) {
			context.refresh();
			var response = context.getBean(JwtTokenService.class).issue(UUID.randomUUID(), "ana@example.com");
			assertThat(response.expiresIn()).isEqualTo(seconds);
			var jwt = context.getBean(JwtDecoder.class).decode(response.accessToken());
			assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(seconds));
		}
	}

	private AnnotationConfigApplicationContext context(MockEnvironment environment) {
		var yaml = new YamlPropertiesFactoryBean();
		yaml.setResources(new ClassPathResource("application.yml"));
		environment.getPropertySources().addLast(new PropertiesPropertySource("config", yaml.getObject()));
		var context = new AnnotationConfigApplicationContext();
		context.setEnvironment(environment);
		context.register(JwtConfig.class);
		return context;
	}

}
