package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "CORS_ALLOWED_ORIGINS=http://localhost:4200")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Transactional
class RegistrationIT {

	private static final String PATH = "/api/v1/auth/register";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encoder;

	private final String email = UUID.randomUUID() + "@example.com";

	@Test
	void createsOnlyPublicProfileAndStoresNormalizedEmailUtcAuditAndBcrypt() throws Exception {
		String password = "😀".repeat(18);
		var result = register(payload("  " + email.toUpperCase(Locale.ROOT) + " ", password))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Ana Pérez"))
			.andExpect(jsonPath("$.email").value(email))
			.andReturn();
		var body = json.readTree(result.getResponse().getContentAsByteArray());
		assertThat(body.propertyNames()).containsExactlyInAnyOrder("id", "name", "email", "createdAt");
		UUID id = UUID.fromString(body.get("id").asString());
		String createdAt = body.get("createdAt").asString();
		assertThat(createdAt).endsWith("Z");

		jdbc.queryForObject("""
				SELECT name, email, password_hash, created_at, updated_at FROM users WHERE id = ?
				""", (rs, row) -> {
			assertThat(rs.getString("name")).isEqualTo("Ana Pérez");
			assertThat(rs.getString("email")).isEqualTo(email);
			String hash = rs.getString("password_hash");
			assertThat(hash).matches("^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}$");
			assertThat(encoder.matches(password, hash)).isTrue();
			assertThat(rs.getTimestamp("created_at").toInstant()).isEqualTo(Instant.parse(createdAt));
			assertThat(rs.getTimestamp("updated_at").toInstant()).isEqualTo(Instant.parse(createdAt));
			return id;
		}, id);
	}

	@Test
	void duplicateAfterNormalizationReturnsConflictAndLeavesOnlyOneRow() throws Exception {
		register(payload(email, "a".repeat(8))).andExpect(status().isCreated());
		register(payload(" " + email.toUpperCase(Locale.ROOT) + " ", "b".repeat(8)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.status").value(409))
			.andExpect(jsonPath("$.error").value("Conflict"))
			.andExpect(jsonPath("$.message").value("El email ya está registrado"))
			.andExpect(jsonPath("$.fieldErrors").doesNotExist())
			.andExpect(jsonPath("$.path").value(PATH))
			.andExpect(jsonPath("$.timestamp").isString());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE lower(email) = ?", Long.class, email))
			.isEqualTo(1L);
	}

	@Test
	void rejectsInvalidFieldsOncePerField() throws Exception {
		badRequest("""
				{"name":"","email":" mal-formado ","password":"corta"}
				""")
			.andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder("name", "email", "password")));
	}

	@Test
	void rejectsExcessBytesWithoutInsertingOrEchoingPassword() throws Exception {
		String password = "ñ".repeat(36) + "x";
		var result = badRequest(payload(email, password))
			.andExpect(jsonPath("$.fieldErrors[0].field").value("password"))
			.andExpect(jsonPath("$.fieldErrors[0].message").isString())
			.andReturn();
		assertThat(json.readTree(result.getResponse().getContentAsByteArray()).toString()).doesNotContain(password);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Long.class, email)).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = {"{", "{\"name\":42}", """
			{"name":"Ana","email":"ana@example.com","password":"abcdefgh","role":"admin"}
			"""})
	void rejectsMalformedJsonWrongTypesAndExtraProperties(String body) throws Exception {
		badRequest(body).andExpect(jsonPath("$.message").value("Solicitud JSON inválida"));
	}

	private ResultActions badRequest(String body) throws Exception {
		return register(body)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.error").value("Bad Request"))
			.andExpect(jsonPath("$.message").isString())
			.andExpect(jsonPath("$.path").value(PATH))
			.andExpect(jsonPath("$.timestamp").isString())
			.andExpect(jsonPath("$.trace").doesNotExist())
			.andExpect(jsonPath("$.exception").doesNotExist());
	}

	private String payload(String address, String password) {
		return json.writeValueAsString(Map.of("name", "Ana Pérez", "email", address, "password", password));
	}

	private ResultActions register(String body) throws Exception {
		return mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
	}

}
