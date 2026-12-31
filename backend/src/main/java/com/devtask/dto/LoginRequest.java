package com.devtask.dto;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.databind.annotation.JsonDeserialize;

public record LoginRequest(
		@JsonDeserialize(using = StrictString.class)
		@NotBlank(message = "es obligatorio")
		@Email(message = "debe ser un email válido")
		@CodePointLength(max = 255, message = "debe tener como máximo 255 caracteres")
		String email,

		@JsonDeserialize(using = StrictString.class)
		@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
		@NotBlank(message = "es obligatoria")
		String password) {

	public LoginRequest {
		if (email != null) {
			email = email.trim().toLowerCase(Locale.ROOT);
		}
	}

	@Override
	public String toString() {
		return "LoginRequest[redacted]";
	}

}
