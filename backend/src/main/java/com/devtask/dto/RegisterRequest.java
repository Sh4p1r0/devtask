package com.devtask.dto;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record RegisterRequest(
		@JsonDeserialize(using = StrictString.class)
		@NotBlank(message = "es obligatorio")
		@CodePointLength(min = 2, max = 100, message = "debe tener entre 2 y 100 caracteres")
		String name,

		@JsonDeserialize(using = StrictString.class)
		@NotBlank(message = "es obligatorio")
		@Email(message = "debe ser un email válido")
		@CodePointLength(max = 255, message = "debe tener como máximo 255 caracteres")
		String email,

		@JsonDeserialize(using = StrictString.class)
		@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
		@NotBlank(message = "es obligatoria")
		@CodePointLength(min = 8, max = 64, message = "debe tener entre 8 y 64 caracteres")
		@MaxUtf8Bytes(72)
		String password) {

	public RegisterRequest {
		if (email != null) {
			email = email.trim().toLowerCase(Locale.ROOT);
		}
	}

	@Override
	public String toString() {
		return "RegisterRequest[redacted]";
	}

	// Jackson convierte números y booleanos a String por defecto.
	public static final class StrictString extends ValueDeserializer<String> {
		@Override
		public String deserialize(JsonParser parser, DeserializationContext context) {
			if (!parser.hasToken(JsonToken.VALUE_STRING)) {
				return context.reportInputMismatch(String.class, "Se requiere una cadena de texto");
			}
			return parser.getString();
		}
	}

}
