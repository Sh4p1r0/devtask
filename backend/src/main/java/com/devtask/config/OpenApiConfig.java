package com.devtask.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("dev")
public class OpenApiConfig {

	@Bean
	public OpenAPI devTaskOpenAPI() {
		return new OpenAPI()
			.info(new Info()
				.title("DevTask API")
				.description("API REST de DevTask")
				.version("v1"));
	}

}
