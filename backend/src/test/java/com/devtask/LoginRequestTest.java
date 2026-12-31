package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devtask.dto.LoginRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

class LoginRequestTest {

	private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
	private static final Validator VALIDATOR = FACTORY.getValidator();
	private static final JsonMapper JSON = JsonMapper.builder()
		.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

	@AfterAll
	static void closeFactory() {
		FACTORY.close();
	}

	@Test
	void normalizesOnlyEmailBeforeValidationAndHidesPassword() {
		var request = JSON.readValue("""
				{"email":"  ANA@Example.COM ","password":" a "}
				""", LoginRequest.class);
		assertThat(request.email()).isEqualTo("ana@example.com");
		assertThat(request.password()).isEqualTo(" a ");
		assertThat(VALIDATOR.validate(request)).isEmpty();
		assertThat(request.toString()).doesNotContain(request.password());
		assertThat(JSON.writeValueAsString(request)).doesNotContain("password", request.password());
	}

	@Test
	void rejectsMissingOrBlankFields() {
		for (var request : new LoginRequest[] {JSON.readValue("{}", LoginRequest.class), new LoginRequest(" ", " ")}) {
			assertThat(VALIDATOR.validate(request)).extracting(v -> v.getPropertyPath().toString())
				.contains("email", "password");
		}
	}

	@Test
	void rejectsMalformedAndOverlongEmail() {
		String domain = ("a".repeat(60) + ".").repeat(3) + "example.com";
		for (String email : new String[] {" invalid ", "a".repeat(61) + "@" + domain}) {
			assertThat(VALIDATOR.validate(new LoginRequest(email, "a"))).isNotEmpty();
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "{\"email\":123}", "{\"email\":true}", "{\"password\":123}",
			"{\"password\":false}", "{\"role\":\"admin\"}" })
	void rejectsWrongTypesAndUnknownProperties(String body) {
		assertThatThrownBy(() -> JSON.readValue(body, LoginRequest.class))
			.isInstanceOf(MismatchedInputException.class);
	}

}
