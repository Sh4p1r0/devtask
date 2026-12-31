package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.SecretKey;

import com.devtask.config.JwtConfig;
import com.devtask.config.SecurityConfig;
import com.devtask.controller.AuthController;
import com.devtask.dto.LoginRequest;
import com.devtask.dto.UserResponse;
import com.devtask.entity.User;
import com.devtask.exception.GlobalExceptionHandler;
import com.devtask.repository.UserRepository;
import com.devtask.security.CustomUserDetailsService;
import com.devtask.security.JwtTokenService;
import com.devtask.security.RestAuthenticationEntryPoint;
import com.devtask.service.AuthService;
import com.devtask.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

class AuthServiceTest {

	private static final String EMAIL = "ana@example.com";
	private static final String PASSWORD = "ñ".repeat(36);
	private static final PasswordEncoder ENCODER = new SecurityConfig().passwordEncoder();
	private static final String HASH = ENCODER.encode(PASSWORD);

	private final UUID id = UUID.randomUUID();
	private final Instant created = Instant.parse("2026-12-31T10:00:00Z");
	private final UserRepository users = mock(UserRepository.class);
	private final UserService profiles = new UserService(users, ENCODER);
	private final JwtConfig config = new JwtConfig();
	private final SecretKey key = config.jwtKey("t".repeat(32));
	private final JwtTokenService tokens = config.jwtTokenService(config.jwtEncoder(key), 60);
	private final AuthService auth = new AuthService(
			new SecurityConfig().authenticationManager(new CustomUserDetailsService(users), ENCODER), tokens);

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void authenticatesWithNormalizedEmailAndAll72PasswordBytes() {
		when(users.findByNormalizedEmail(EMAIL)).thenReturn(Optional.of(user()));
		var response = auth.login(new LoginRequest("  ANA@EXAMPLE.COM ", PASSWORD));
		var token = config.jwtDecoder(key).decode(response.accessToken());
		assertThat(token.getSubject()).isEqualTo(id.toString());
		assertThat(token.getClaimAsString("email")).isEqualTo(EMAIL);
	}

	@Test
	void wrongPasswordUnknownAccountAndOverlongPasswordShareOneUnauthorizedResponse() throws Exception {
		when(users.findByNormalizedEmail(EMAIL)).thenReturn(Optional.of(user()));
		var mvc = MockMvcBuilders.standaloneSetup(new AuthController(profiles, auth))
			.setControllerAdvice(new GlobalExceptionHandler()).build();
		var json = JsonMapper.builder().build();
		for (var attempt : new LoginRequest[] {new LoginRequest(EMAIL, "wrong"),
				new LoginRequest("missing@example.com", PASSWORD), new LoginRequest(EMAIL, PASSWORD + "x")}) {
			String payload = json.writeValueAsString(Map.of("email", attempt.email(), "password", attempt.password()));
			mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(payload))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.message").value("Credenciales inválidas"))
				.andExpect(jsonPath("$.accessToken").doesNotExist());
		}
	}

	@Test
	void findsPublicProfileBySubject() {
		when(users.findById(id)).thenReturn(Optional.of(user()));
		assertThat(profiles.profile(id)).isEqualTo(new UserResponse(id, "Ana", EMAIL, created));
	}

	@Test
	void readsProfileFromVerifiedSubjectEvenIfClaimEmailDiffers() throws Exception {
		when(users.findById(id)).thenReturn(Optional.of(user()));
		String token = tokens.issue(id, "previous@example.com").accessToken();
		profileMvc().perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id.toString()))
			.andExpect(jsonPath("$.email").value(EMAIL))
			.andExpect(jsonPath("$.passwordHash").doesNotExist());
	}

	@Test
	void missingProfileAndInvalidSignatureReturnUnauthorized() throws Exception {
		var mvc = profileMvc();
		String valid = tokens.issue(id, EMAIL).accessToken();
		for (String token : new String[] {JwtFixtures.tamper(valid), valid}) {
			mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.message").value("No autenticado o token inválido"))
				.andExpect(jsonPath("$.path").value("/api/v1/auth/me"));
		}
	}

	private MockMvc profileMvc() {
		var provider = new JwtAuthenticationProvider(config.jwtDecoder(key));
		var bearer = new BearerTokenAuthenticationFilter(new ProviderManager(provider));
		bearer.setAuthenticationEntryPoint(new RestAuthenticationEntryPoint(JsonMapper.builder().build()));
		return MockMvcBuilders.standaloneSetup(new AuthController(profiles, auth))
			.setControllerAdvice(new GlobalExceptionHandler())
			.setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
			.addFilters(bearer).build();
	}

	private User user() {
		var user = new User("Ana", EMAIL, HASH);
		ReflectionTestUtils.setField(user, "id", id);
		ReflectionTestUtils.setField(user, "createdAt", created);
		return user;
	}

}
