package com.devtask;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

final class TestDatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {

	static final String REQUIRED_DATABASE = "devtask_test";

	private static final Pattern POSTGRES_JDBC_URL =
			Pattern.compile("^jdbc:postgresql://[^/]+/([^/?#]+)(?:\\?.*)?$", Pattern.CASE_INSENSITIVE);

	@Override
	public void initialize(ConfigurableApplicationContext applicationContext) {
		validate(applicationContext.getEnvironment().getProperty("spring.datasource.url"));
	}

	static void validate(String jdbcUrl) {
		if (jdbcUrl == null || jdbcUrl.isBlank()) {
			throw new IllegalStateException("La URL de pruebas no está configurada; debe apuntar a devtask_test");
		}
		Matcher matcher = POSTGRES_JDBC_URL.matcher(jdbcUrl.trim());
		if (!matcher.matches() || !REQUIRED_DATABASE.equals(matcher.group(1))) {
			throw new IllegalStateException("La URL de pruebas debe apuntar exclusivamente a la base devtask_test");
		}
	}

}
