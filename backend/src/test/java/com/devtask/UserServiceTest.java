package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;

import com.devtask.config.SecurityConfig;
import com.devtask.controller.AuthController;
import com.devtask.dto.RegisterRequest;
import com.devtask.entity.User;
import com.devtask.exception.GlobalExceptionHandler;
import com.devtask.repository.UserRepository;
import com.devtask.service.AuthService;
import com.devtask.service.UserService;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

class UserServiceTest {

	private static final String PATH = "/api/v1/auth/register";
	private static final String EMAIL = "ana.perez@example.com";

	private final UserRepository users = mock(UserRepository.class);
	private final PasswordEncoder encoder = new SecurityConfig().passwordEncoder();
	private final UserService service = new UserService(users, encoder);
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AuthController(service, mock(AuthService.class)))
		.setControllerAdvice(new GlobalExceptionHandler())
		.build();

	@Test
	void mapsSavedUserToOnlyTheFourPublicFields() throws Exception {
		UUID id = UUID.randomUUID();
		Instant createdAt = Instant.parse("2026-12-31T12:00:00Z");
		String password = " " + "ñ".repeat(35) + " ";
		when(users.saveAndFlush(any(User.class))).thenAnswer(call -> {
			User saved = call.getArgument(0);
			String hash = (String) ReflectionTestUtils.getField(saved, "passwordHash");
			assertThat(encoder.matches(password, hash)).isTrue();
			ReflectionTestUtils.setField(saved, "id", id);
			ReflectionTestUtils.setField(saved, "createdAt", createdAt);
			return saved;
		});

		var result = register(password)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value(id.toString()))
			.andExpect(jsonPath("$.name").value("Ana"))
			.andExpect(jsonPath("$.email").value(EMAIL))
			.andExpect(jsonPath("$.createdAt").value(createdAt.toString()))
			.andReturn();
		var body = JsonMapper.builder().build().readTree(result.getResponse().getContentAsByteArray());
		assertThat(body.propertyNames()).containsExactlyInAnyOrder("id", "name", "email", "createdAt");
	}

	@Test
	void reportsConflictBeforeInsertingNormalizedDuplicate() throws Exception {
		when(users.existsByNormalizedEmail(EMAIL)).thenReturn(true);
		expectConflict();
	}

	@Test
	void reportsSameConflictWhenAnotherRegistrationWinsTheRace() throws Exception {
		when(users.saveAndFlush(any(User.class))).thenThrow(violation("ux_users_lower_email"));
		expectConflict();
	}

	@Test
	void recognizesUniqueIndexEvenWhenHibernateCannotExtractItsLocalizedName() throws Exception {
		var sql = new SQLException("restricción única «ux_users_lower_email»", "23505");
		var cause = new ConstraintViolationException("constraint", sql, null);
		when(users.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("insert", cause));
		expectConflict();
	}

	@Test
	void doesNotMislabelOtherIntegrityViolationsAsDuplicateEmail() {
		var failure = violation("users_pkey");
		when(users.saveAndFlush(any(User.class))).thenThrow(failure);
		var request = new RegisterRequest("Ana", EMAIL, "a".repeat(8));
		assertThatThrownBy(() -> service.register(request)).isSameAs(failure);
	}

	@ParameterizedTest
	@ValueSource(ints = {7, 65})
	void returnsBadRequestForPasswordsOutsideCharacterLimits(int length) throws Exception {
		register("a".repeat(length))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
	}

	@Test
	void rejects73BytesWithASafeFieldError() throws Exception {
		String password = "ñ".repeat(36) + "a";
		var result = register(password)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.error").value("Bad Request"))
			.andExpect(jsonPath("$.path").value(PATH))
			.andExpect(jsonPath("$.fieldErrors[0].field").value("password"))
			.andExpect(jsonPath("$.fieldErrors[0].message").value("debe tener como máximo 72 bytes en UTF-8"))
			.andReturn();
		assertThat(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
			.doesNotContain(password);
	}

	@Test
	void reportsOneErrorPerFieldWithoutEchoingInput() throws Exception {
		var result = mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name":"","email":"  incorrecto  ","password":"corta"}
						"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.length()").value(3))
			.andReturn();
		assertThat(result.getResponse().getContentAsString()).doesNotContain("corta", "incorrecto");
	}

	private void expectConflict() throws Exception {
		register("a".repeat(8))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.status").value(409))
			.andExpect(jsonPath("$.error").value("Conflict"))
			.andExpect(jsonPath("$.path").value(PATH))
			.andExpect(jsonPath("$.message").value("El email ya está registrado"))
			.andExpect(jsonPath("$.timestamp").isString())
			.andExpect(jsonPath("$.fieldErrors").doesNotExist());
	}

	private ResultActions register(String password) throws Exception {
		return mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
				{"name":"Ana","email":"  Ana.Perez@Example.com ","password":"%s"}
				""".formatted(password)));
	}

	private static DataIntegrityViolationException violation(String name) {
		var cause = new ConstraintViolationException("constraint", new SQLException("duplicate", "23505"), name);
		return new DataIntegrityViolationException("insert", cause);
	}

}
