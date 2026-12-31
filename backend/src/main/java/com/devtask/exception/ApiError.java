package com.devtask.exception;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
		String timestamp,
		int status,
		String error,
		String message,
		String path,
		List<FieldError> fieldErrors) {

	public ApiError {
		fieldErrors = (fieldErrors == null || fieldErrors.isEmpty()) ? null : List.copyOf(fieldErrors);
	}

	public static ApiError of(int status, String error, String message, String path) {
		return of(status, error, message, path, null);
	}

	public static ApiError of(int status, String error, String message, String path, List<FieldError> fieldErrors) {
		return new ApiError(
				Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(),
				status,
				error,
				message,
				path,
				fieldErrors);
	}

	public record FieldError(String field, String message) {
	}

}
