package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.devtask.security.RestAccessDeniedHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "CORS_ALLOWED_ORIGINS=http://localhost:4200")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
class SecurityBaseIT {

	private static final String TIMESTAMP_PATTERN = "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RestAccessDeniedHandler accessDeniedHandler;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void healthEndpointIsPublicAndDoesNotExposeDetails() throws Exception {
		mockMvc.perform(get("/actuator/health"))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith(
					MediaType.parseMediaType("application/vnd.spring-boot.actuator.v3+json")))
			.andExpect(jsonPath("$.status").value("UP"))
			.andExpect(jsonPath("$.details").doesNotExist())
			.andExpect(jsonPath("$.components").doesNotExist());
	}

	@Test
	void protectedRouteWithoutTokenReturns401JsonWithoutSessionOrBasicChallenge() throws Exception {
		mockMvc.perform(get("/api/v1/projects"))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
			.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
			.andExpect(jsonPath("$.timestamp", matchesPattern(TIMESTAMP_PATTERN)))
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.error").value("Unauthorized"))
			.andExpect(jsonPath("$.message").value("No autenticado o token inválido"))
			.andExpect(jsonPath("$.path").value("/api/v1/projects"))
			.andExpect(jsonPath("$.fieldErrors").doesNotExist())
			.andExpect(jsonPath("$.trace").doesNotExist())
			.andExpect(jsonPath("$.exception").doesNotExist());
	}

	@Test
	void protectedPostWithoutCsrfTokenIsNotBlockedByCsrf() throws Exception {
		mockMvc.perform(post("/api/v1/projects")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401));
	}

	@Test
	void swaggerIsNotPublicInTestProfile() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401));
		mockMvc.perform(get("/swagger-ui/index.html"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401));
	}

	@Test
	void registerAndLoginArePublicInSecurityChain() throws Exception {
		mockMvc.perform(post("/api/v1/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.error").value("Bad Request"))
			.andExpect(jsonPath("$.fieldErrors.length()").value(3));
		mockMvc.perform(post("/api/v1/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.fieldErrors.length()").value(2));
	}

	@Test
	void corsAllowsOnlyConfiguredOrigin() throws Exception {
		mockMvc.perform(options("/api/v1/projects")
				.header(HttpHeaders.ORIGIN, "http://localhost:4200")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"));
	}

	@Test
	void accessDeniedHandlerReturns403Json() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/projects");
		request.setRequestURI("/api/v1/projects");
		MockHttpServletResponse response = new MockHttpServletResponse();

		accessDeniedHandler.handle(request, response, new AccessDeniedException("Acceso denegado"));

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);
		JsonNode body = jsonMapper.readTree(response.getContentAsByteArray());
		assertThat(body.get("timestamp").asText()).matches(TIMESTAMP_PATTERN);
		assertThat(body.get("status").asInt()).isEqualTo(403);
		assertThat(body.get("error").asText()).isEqualTo("Forbidden");
		assertThat(body.get("message").asText()).isEqualTo("Acceso denegado");
		assertThat(body.get("path").asText()).isEqualTo("/api/v1/projects");
		assertThat(body.has("fieldErrors")).isFalse();
		assertThat(body.has("trace")).isFalse();
		assertThat(body.has("exception")).isFalse();
	}

}
