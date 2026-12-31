package com.devtask;

import static org.assertj.core.api.Assertions.assertThat;

import com.devtask.config.SecurityConfig;
import org.junit.jupiter.api.Test;

class PasswordEncoderTest {

	@Test
	void hashesAll72BytesWithBcryptCost12() {
		var encoder = new SecurityConfig().passwordEncoder();
		String password = "ñ".repeat(36);
		String hash = encoder.encode(password);

		assertThat(hash).isNotEqualTo(password).matches("^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}$");
		assertThat(encoder.matches(password, hash)).isTrue();
		assertThat(encoder.matches("ñ".repeat(35) + "á", hash)).isFalse();
	}

}
