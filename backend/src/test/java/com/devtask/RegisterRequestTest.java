package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devtask.dto.RegisterRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

class RegisterRequestTest {

	private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
	private static final Validator VALIDATOR = FACTORY.getValidator();
	private static final JsonMapper JSON = JsonMapper.builder().build();

	@AfterAll
	static void closeFactory() {
		FACTORY.close();
	}

	@Test
	void normalizesEmailBeforeValidationAndPreservesPassword() {
		var request = JSON.readValue("""
				{"name":"Ana Pérez","email":"  Ana.Perez@Example.com ","password":" abcdef "}
				""", RegisterRequest.class);

		assertThat(request.email()).isEqualTo("ana.perez@example.com");
		assertThat(request.password()).isEqualTo(" abcdef ");
		assertThat(VALIDATOR.validate(request)).isEmpty();
		assertThat(request.toString()).doesNotContain(request.password());
		assertThat(JSON.writeValueAsString(request)).doesNotContain("password", request.password());
	}

	@Test
	void requiresAllThreeFields() {
		var request = JSON.readValue("{}", RegisterRequest.class);
		assertThat(VALIDATOR.validate(request))
			.extracting(v -> v.getPropertyPath().toString())
			.containsExactlyInAnyOrder("name", "email", "password");
	}

	@Test
	void rejectsInvalidEmailAndTooLongEmailAfterNormalization() {
		String domain = ("a".repeat(60) + ".").repeat(3) + "example.com";
		assertInvalid("email", "  incorrecto  ");
		assertInvalid("email", "  ");
		assertInvalid("email", "a".repeat(61) + "@" + domain);
	}

	@Test
	void checksNameLengthAndRejectsBlankNames() {
		assertInvalid("name", "A");
		assertInvalid("name", "  ");
		assertInvalid("name", "A".repeat(101));
	}

	@Test
	void acceptsInclusiveCharacterAndByteLimits() {
		assertThat(VALIDATOR.validate(new RegisterRequest("Al", "a@example.com", "a".repeat(8)))).isEmpty();
		assertThat(VALIDATOR.validate(new RegisterRequest("A".repeat(100), "a@example.com", "a".repeat(64))))
			.isEmpty();
		assertThat(VALIDATOR.validateValue(RegisterRequest.class, "password", "ñ".repeat(36))).isEmpty();
		assertThat(VALIDATOR.validateValue(RegisterRequest.class, "password", "😀".repeat(18))).isEmpty();
	}

	@Test
	void rejectsOutOfRangeCharactersAndMultibyteOverflow() {
		assertInvalid("password", "a".repeat(7));
		assertInvalid("password", "😀".repeat(7));
		assertInvalid("password", "a".repeat(65));
		assertInvalid("password", "ñ".repeat(36) + "a");
		assertInvalid("password", "😀".repeat(19));
	}

	@ParameterizedTest
	@ValueSource(strings = {"{\"name\":42}", "{\"password\":12345678}", "{\"email\":false}"})
	void rejectsNonStringValues(String json) {
		assertThatThrownBy(() -> JSON.readValue(json, RegisterRequest.class))
			.isInstanceOf(MismatchedInputException.class);
	}

	private static void assertInvalid(String field, String value) {
		assertThat(VALIDATOR.validateValue(RegisterRequest.class, field, value)).isNotEmpty();
	}

}
