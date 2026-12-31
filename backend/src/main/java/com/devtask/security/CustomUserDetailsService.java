package com.devtask.security;

import java.util.List;
import java.util.UUID;

import com.devtask.entity.User;
import com.devtask.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

	private final UserRepository users;

	public CustomUserDetailsService(UserRepository users) {
		this.users = users;
	}

	@Override
	public UserDetails loadUserByUsername(String email) {
		return users.findByNormalizedEmail(email)
			.map(Principal::new)
			.orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas"));
	}

	public static final class Principal extends org.springframework.security.core.userdetails.User {

		private final UUID id;

		private Principal(User user) {
			super(user.getEmail(), user.passwordHash(), List.of());
			this.id = user.getId();
		}

		public UUID id() {
			return id;
		}

	}

}
