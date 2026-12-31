package com.devtask.service;

import java.sql.SQLException;
import java.util.UUID;

import com.devtask.dto.RegisterRequest;
import com.devtask.dto.UserResponse;
import com.devtask.entity.User;
import com.devtask.exception.EmailAlreadyExistsException;
import com.devtask.mapper.UserMapper;
import com.devtask.repository.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

	private static final String EMAIL_INDEX = "ux_users_lower_email";

	private final UserRepository users;
	private final PasswordEncoder encoder;

	public UserService(UserRepository users, PasswordEncoder encoder) {
		this.users = users;
		this.encoder = encoder;
	}

	@Transactional
	public UserResponse register(RegisterRequest request) {
		// El constructor de RegisterRequest ya normalizó el email antes de validar.
		if (users.existsByNormalizedEmail(request.email())) {
			throw new EmailAlreadyExistsException();
		}

		User user = new User(request.name(), request.email(), encoder.encode(request.password()));
		try {
			// Ejecutar el INSERT aquí permite detectar una carrera antes del commit.
			return UserMapper.toResponse(users.saveAndFlush(user));
		}
		catch (DataIntegrityViolationException exception) {
			if (isDuplicateEmail(exception)) {
				throw new EmailAlreadyExistsException();
			}
			throw exception;
		}
	}

	@Transactional(readOnly = true)
	public UserResponse profile(UUID userId) {
		return users.findById(userId)
			.map(UserMapper::toResponse)
			.orElseThrow(() -> new InsufficientAuthenticationException("No autenticado o token inválido"));
	}

	private static boolean isDuplicateEmail(DataIntegrityViolationException exception) {
		for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
			if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
				return EMAIL_INDEX.equals(violation.getConstraintName());
			}
			// Con mensajes localizados Hibernate puede no extraer el nombre del índice.
			if (cause instanceof SQLException sql && "23505".equals(sql.getSQLState())
					&& sql.getMessage() != null && sql.getMessage().contains(EMAIL_INDEX)) {
				return true;
			}
		}
		return false;
	}

}
