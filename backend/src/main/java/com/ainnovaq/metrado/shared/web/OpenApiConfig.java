package com.ainnovaq.metrado.shared.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {

	static final String SESSION = "session";

	static final String CSRF = "csrf";

	@Bean
	OpenAPI metradoOpenApi() {
		return new OpenAPI()
			.info(new Info().title("AINNOVAQ — Metrado y presupuesto")
				.version("1.0")
				.description("""
						API of the AI web system for quantity takeoffs and budgets of AINNOVAQ. Sign in with \
						POST /api/auth/login: the session travels in the httpOnly cookie access_token. Requests that \
						change data also send the X-XSRF-TOKEN header with the value of the XSRF-TOKEN cookie (GET /api/auth/csrf). \
						Errors follow RFC 9457 with a stable «code». Requirement codes (RF-xx, UC-xx) refer to \
						Documento_Proyecto_AINNOVAQ_v2.docx."""))
			.components(new Components()
				.addSecuritySchemes(SESSION,
						new SecurityScheme().type(SecurityScheme.Type.APIKEY)
							.in(SecurityScheme.In.COOKIE)
							.name("access_token")
							.description("JWT of 15 minutes; POST /api/auth/refresh renews it"))
				.addSecuritySchemes(CSRF,
						new SecurityScheme().type(SecurityScheme.Type.APIKEY)
							.in(SecurityScheme.In.HEADER)
							.name("X-XSRF-TOKEN")
							.description("Same value as the XSRF-TOKEN cookie; required by POST, PUT, PATCH and DELETE")))
			.addSecurityItem(new SecurityRequirement().addList(SESSION).addList(CSRF));
	}

}
