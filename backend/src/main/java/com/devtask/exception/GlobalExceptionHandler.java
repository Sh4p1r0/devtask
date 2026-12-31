package com.devtask.exception;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiError> handleMethodArgumentNotValid(
			MethodArgumentNotValidException exception,
			HttpServletRequest request) {

		Map<String, ApiError.FieldError> fieldErrors = new LinkedHashMap<>();
		for (var error : exception.getBindingResult().getFieldErrors()) {
			fieldErrors.putIfAbsent(error.getField(),
					new ApiError.FieldError(error.getField(), safeMessage(error.getDefaultMessage())));
		}
		return build(HttpStatus.BAD_REQUEST, "Error de validación", request, List.copyOf(fieldErrors.values()));
	}

	@ExceptionHandler(HandlerMethodValidationException.class)
	public ResponseEntity<ApiError> handleHandlerMethodValidation(
			HandlerMethodValidationException exception,
			HttpServletRequest request) {

		List<ApiError.FieldError> fieldErrors = exception.getParameterValidationResults()
			.stream()
			.flatMap(result -> {
				String parameterName = result.getMethodParameter().getParameterName();
				String field = parameterName != null ? parameterName : "param";
				return result.getResolvableErrors()
					.stream()
					.map(error -> new ApiError.FieldError(field, safeMessage(error.getDefaultMessage())));
			})
			.toList();
		return build(HttpStatus.BAD_REQUEST, "Error de validación", request, fieldErrors);
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<ApiError> handleConstraintViolation(
			ConstraintViolationException exception,
			HttpServletRequest request) {

		List<ApiError.FieldError> fieldErrors = exception.getConstraintViolations()
			.stream()
			.map(violation -> {
				String path = violation.getPropertyPath().toString();
				String field = path.contains(".")
						? path.substring(path.lastIndexOf('.') + 1)
						: path;
				return new ApiError.FieldError(field, safeMessage(violation.getMessage()));
			})
			.toList();
		return build(HttpStatus.BAD_REQUEST, "Error de validación", request, fieldErrors);
	}

	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ResponseEntity<ApiError> handleMissingServletRequestParameter(
			MissingServletRequestParameterException exception,
			HttpServletRequest request) {

		List<ApiError.FieldError> fieldErrors = List.of(
				new ApiError.FieldError(exception.getParameterName(), "es obligatorio"));
		return build(HttpStatus.BAD_REQUEST, "Error de validación", request, fieldErrors);
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ApiError> handleMethodArgumentTypeMismatch(
			MethodArgumentTypeMismatchException exception,
			HttpServletRequest request) {

		List<ApiError.FieldError> fieldErrors = List.of(
				new ApiError.FieldError(exception.getName(), "valor inválido"));
		return build(HttpStatus.BAD_REQUEST, "Error de validación", request, fieldErrors);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiError> handleHttpMessageNotReadable(
			HttpMessageNotReadableException exception,
			HttpServletRequest request) {

		return build(HttpStatus.BAD_REQUEST, "Solicitud JSON inválida", request, null);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ApiError> handleNoResourceFound(
			NoResourceFoundException exception,
			HttpServletRequest request) {

		return build(HttpStatus.NOT_FOUND, "Recurso no encontrado", request, null);
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ApiError> handleMethodNotSupported(
			HttpRequestMethodNotSupportedException exception,
			HttpServletRequest request) {

		return build(HttpStatus.METHOD_NOT_ALLOWED, "Método no permitido", request, null);
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<ApiError> handleMediaTypeNotSupported(
			HttpMediaTypeNotSupportedException exception,
			HttpServletRequest request) {

		return build(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Tipo de contenido no soportado", request, null);
	}

	@ExceptionHandler(BadCredentialsException.class)
	public ResponseEntity<ApiError> handleBadCredentials(BadCredentialsException exception, HttpServletRequest request) {
		return build(HttpStatus.UNAUTHORIZED, "Credenciales inválidas", request, null);
	}

	@ExceptionHandler(InsufficientAuthenticationException.class)
	public ResponseEntity<ApiError> handleUnauthenticated(
			InsufficientAuthenticationException exception, HttpServletRequest request) {
		return build(HttpStatus.UNAUTHORIZED, safeMessageForStatus(HttpStatus.UNAUTHORIZED), request, null);
	}

	@ExceptionHandler(EmailAlreadyExistsException.class)
	public ResponseEntity<ApiError> handleEmailAlreadyExists(
			EmailAlreadyExistsException exception,
			HttpServletRequest request) {

		return build(HttpStatus.CONFLICT, exception.getMessage(), request, null);
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ApiError> handleDataIntegrityViolation(
			DataIntegrityViolationException exception,
			HttpServletRequest request) {

		return build(HttpStatus.CONFLICT, "Conflicto al procesar la solicitud", request, null);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiError> handleUnexpected(Exception exception, HttpServletRequest request) {
		if (exception instanceof ErrorResponse errorResponse
				&& errorResponse.getStatusCode().is4xxClientError()) {
			HttpStatus status = HttpStatus.resolve(errorResponse.getStatusCode().value());
			if (status != null) {
				return build(status, safeMessageForStatus(status), request, null);
			}
		}
		log.error("Error no controlado en {} {}", request.getMethod(), request.getRequestURI(), exception);
		return build(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servidor", request, null);
	}

	private static ResponseEntity<ApiError> build(
			HttpStatus status,
			String message,
			HttpServletRequest request,
			List<ApiError.FieldError> fieldErrors) {

		ApiError body = ApiError.of(
				status.value(),
				status.getReasonPhrase(),
				message,
				request.getRequestURI(),
				fieldErrors);
		return ResponseEntity.status(status)
			.contentType(MediaType.APPLICATION_JSON)
			.body(body);
	}

	private static String safeMessageForStatus(HttpStatusCode status) {
		HttpStatus resolved = HttpStatus.resolve(status.value());
		if (resolved == null) {
			return "Solicitud inválida";
		}
		return switch (resolved) {
			case BAD_REQUEST -> "Solicitud inválida";
			case UNAUTHORIZED -> "No autenticado o token inválido";
			case FORBIDDEN -> "Acceso denegado";
			case NOT_FOUND -> "Recurso no encontrado";
			case METHOD_NOT_ALLOWED -> "Método no permitido";
			case CONFLICT -> "Conflicto al procesar la solicitud";
			default -> "Solicitud inválida";
		};
	}

	private static String safeMessage(String message) {
		return Objects.requireNonNullElse(message, "valor inválido");
	}

}
