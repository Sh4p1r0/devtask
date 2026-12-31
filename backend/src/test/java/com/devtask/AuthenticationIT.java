package com.devtask;

import static com.devtask.JwtFixtures.claims;
import static com.devtask.JwtFixtures.sign;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.PlainJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "CORS_ALLOWED_ORIGINS=http://localhost:4200")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Transactional
class AuthenticationIT {

	private static final String LOGIN = "/api/v1/auth/login";
	private static final String ME = "/api/v1/auth/me";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Value("${app.jwt.secret}")
	private String testKey;

	@Value("${app.jwt.expiration-minutes}")
	private int minutes;

	private final String email = UUID.randomUUID() + "@example.com";
	private final String password = "ñ".repeat(36);

	@Test
	void registersLogsInAndReadsOnlyTheAuthenticatedProfileWithoutSession() throws Exception {
		JsonNode profile = register();
		var login = login("  " + email.toUpperCase(Locale.ROOT) + " ", password)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.tokenType").value("Bearer"))
			.andExpect(jsonPath("$.expiresIn").value(minutes * 60));
		JsonNode response = body(login);
		assertThat(response.propertyNames()).containsExactlyInAnyOrder("accessToken", "tokenType", "expiresIn");
		var me = mvc.perform(get(ME)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + response.get("accessToken").asString())
				.param("id", UUID.randomUUID().toString()).header("X-User-Id", UUID.randomUUID()))
			.andExpect(status().isOk())
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
		assertThat(profile.propertyNames()).containsExactlyInAnyOrder("id", "name", "email", "createdAt");
		assertThat(body(me)).isEqualTo(profile);
	}

	@Test
	void rejectsInvalidCredentialsWithoutDisclosingWhetherEmailExists() throws Exception {
		register();
		unauthorized(login(email, "wrong"), LOGIN, "Credenciales inválidas");
		unauthorized(login(UUID.randomUUID() + "@example.com", password), LOGIN, "Credenciales inválidas");
		unauthorized(login(email, password + "x"), LOGIN, "Credenciales inválidas");
	}

	@ParameterizedTest
	@ValueSource(strings = {"{", "{\"email\":12,\"password\":\"a\"}",
			"{\"email\":\"ana@example.com\",\"password\":false}",
			"{\"email\":\"ana@example.com\",\"password\":\"a\",\"extra\":true}"})
	void rejectsInvalidJsonTypesOrUnknownFields(String payload) throws Exception {
		badRequest(payload).andExpect(jsonPath("$.message").value("Solicitud JSON inválida"));
	}

	@Test
	void rejectsMissingFieldsAndMalformedEmailWithFieldErrors() throws Exception {
		badRequest("{}").andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder("email", "password")));
		badRequest("""
				{"email":" incorrecto ", "password":"a"}
				""").andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
	}

	@Test
	void rejectsMissingHeaderWrongSchemeAndMalformedBearer() throws Exception {
		unauthorized(mvc.perform(get(ME)), ME, "No autenticado o token inválido");
		rejectHeader("Bearer not-a-jwt");
		rejectHeader("Bearer invalid token");
		rejectHeader("Basic invalid");
	}

	@Test
	void invalidTokensCannotReadAnExistingProfile() throws Exception {
		JsonNode profile = register();
		UUID id = UUID.fromString(profile.get("id").asString());
		String valid = sign(claims(id), testKey, JWSAlgorithm.HS256);
		assertThat(body(mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + valid))
			.andExpect(status().isOk()))).isEqualTo(profile);
		rejectHeader(valid);
		rejectHeader("Bearer " + JwtFixtures.tamper(valid));
		rejectHeader("Bearer " + sign(claims(id), "x".repeat(64), JWSAlgorithm.HS256));
		rejectHeader("Bearer " + sign(claims(id).expirationTime(Date.from(Instant.now().minusSeconds(1))),
				testKey, JWSAlgorithm.HS256));
		rejectHeader("Bearer " + sign(claims(id).issuer("other"), testKey, JWSAlgorithm.HS256));
		rejectHeader("Bearer " + sign(claims(id), testKey, JWSAlgorithm.HS512));
		rejectHeader("Bearer " + new PlainJWT(claims(id).build()).serialize());
	}

	@Test
	void rejectsInvalidAndMissingUsersEvenIfEmailMatchesAnAccount() throws Exception {
		JsonNode profile = register();
		var claims = claims(UUID.randomUUID()).claim("email", profile.get("email").asString());
		rejectHeader("Bearer " + sign(claims, testKey, JWSAlgorithm.HS256));
		rejectHeader("Bearer " + sign(claims.subject("invalid"), testKey, JWSAlgorithm.HS256));
	}

	private JsonNode register() throws Exception {
		String payload = json.writeValueAsString(Map.of("name", "Ana", "email", email, "password", password));
		return body(mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(payload))
			.andExpect(status().isCreated()));
	}

	private ResultActions login(String address, String candidate) throws Exception {
		String payload = json.writeValueAsString(Map.of("email", address, "password", candidate));
		return mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(payload))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}

	private ResultActions badRequest(String payload) throws Exception {
		return mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(payload))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.error").value("Bad Request"))
			.andExpect(jsonPath("$.timestamp").isString())
			.andExpect(jsonPath("$.path").value(LOGIN))
			.andExpect(jsonPath("$.accessToken").doesNotExist());
	}

	private void rejectHeader(String header) throws Exception {
		unauthorized(mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, header)), ME, "No autenticado o token inválido");
	}

	private void unauthorized(ResultActions result, String path, String message) throws Exception {
		var error = body(result.andExpect(status().isUnauthorized())
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
			.andExpect(jsonPath("$.timestamp").isString())
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.error").value("Unauthorized"))
			.andExpect(jsonPath("$.message").value(message))
			.andExpect(jsonPath("$.path").value(path)));
		assertThat(error.propertyNames()).containsExactlyInAnyOrder("timestamp", "status", "error", "message", "path");
	}

	private JsonNode body(ResultActions result) throws Exception {
		var exchange = result.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andReturn();
		assertThat(exchange.getRequest().getSession(false)).isNull();
		return json.readTree(exchange.getResponse().getContentAsByteArray());
	}

}
