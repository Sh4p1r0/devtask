package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

class TestDatabaseGuardTest {

	@Test
	void acceptsDevtaskTestDatabaseUrl() {
		TestDatabaseGuard.validate("jdbc:postgresql://localhost:5432/devtask_test");
		TestDatabaseGuard.validate("jdbc:postgresql://localhost:5432/devtask_test?sslmode=disable");
	}

	@Test
	void rejectsAnyOtherDatabaseUrl() {
		assertThatThrownBy(() -> TestDatabaseGuard.validate("jdbc:postgresql://localhost:5432/devtask"))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> TestDatabaseGuard.validate("jdbc:postgresql://localhost:5432/devtask_test_extra"))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> TestDatabaseGuard.validate("jdbc:mysql://localhost:3306/devtask_test"))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> TestDatabaseGuard.validate(null))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> TestDatabaseGuard.validate(" "))
			.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void testProfileTargetsDevtaskTestAndKeepsRequiredSettings() throws IOException {
		YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
		List<PropertySource<?>> sources = loader.load("application-test", new ClassPathResource("application-test.yml"));
		assertThat(sources).isNotEmpty();

		Object url = null;
		Object username = null;
		Object password = null;
		Object ddlAuto = null;
		Object flywayEnabled = null;
		Object apiDocsEnabled = null;
		Object swaggerUiEnabled = null;
		for (PropertySource<?> source : sources) {
			if (source.containsProperty("spring.datasource.url")) {
				url = source.getProperty("spring.datasource.url");
			}
			if (source.containsProperty("spring.datasource.username")) {
				username = source.getProperty("spring.datasource.username");
			}
			if (source.containsProperty("spring.datasource.password")) {
				password = source.getProperty("spring.datasource.password");
			}
			if (source.containsProperty("spring.jpa.hibernate.ddl-auto")) {
				ddlAuto = source.getProperty("spring.jpa.hibernate.ddl-auto");
			}
			if (source.containsProperty("spring.flyway.enabled")) {
				flywayEnabled = source.getProperty("spring.flyway.enabled");
			}
			if (source.containsProperty("springdoc.api-docs.enabled")) {
				apiDocsEnabled = source.getProperty("springdoc.api-docs.enabled");
			}
			if (source.containsProperty("springdoc.swagger-ui.enabled")) {
				swaggerUiEnabled = source.getProperty("springdoc.swagger-ui.enabled");
			}
		}

		assertThat(url).isEqualTo("jdbc:postgresql://localhost:5432/devtask_test");
		TestDatabaseGuard.validate((String) url);
		assertThat(username).isEqualTo("${DB_USERNAME}");
		assertThat(password).isEqualTo("${DB_PASSWORD}");
		assertThat(ddlAuto).isEqualTo("validate");
		assertThat(flywayEnabled).isEqualTo(true);
		assertThat(apiDocsEnabled).isEqualTo(false);
		assertThat(swaggerUiEnabled).isEqualTo(false);
	}

}
