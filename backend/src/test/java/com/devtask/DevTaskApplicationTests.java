package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
class DevTaskApplicationTests {

	@Value("${spring.datasource.url}")
	private String datasourceUrl;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void contextLoadsAgainstDevtaskTest() {
		TestDatabaseGuard.validate(datasourceUrl);
		assertThat(jdbcTemplate.queryForObject("SELECT current_database()", String.class))
			.isEqualTo("devtask_test");
	}

	@Test
	void flywayAppliesV1SchemaInDevtaskTest() {
		var applied = jdbcTemplate.queryForList(
				"SELECT version, description, script, success FROM flyway_schema_history WHERE version = '1'");
		assertThat(applied).hasSize(1);
		assertThat(applied.getFirst())
			.containsEntry("version", "1")
			.containsEntry("description", "init schema")
			.containsEntry("script", "V1__init_schema.sql")
			.containsEntry("success", true);

		List<String> tables = jdbcTemplate.queryForList(
				"SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
				String.class);
		assertThat(tables).contains("users", "projects", "tasks");
	}

	@Test
	void rejectsUnknownJsonProperties() {
		assertThat(jsonMapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isTrue();
		assertThatThrownBy(() -> jsonMapper.readValue(
				"{\"name\":\"conocido\",\"desconocido\":true}",
				SamplePayload.class))
			.isInstanceOf(UnrecognizedPropertyException.class);
	}

	public record SamplePayload(String name) {
	}

}
