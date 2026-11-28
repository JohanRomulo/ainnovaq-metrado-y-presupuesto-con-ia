package com.ainnovaq.metrado.shared.aiservice;

import java.io.InputStream;

import com.ainnovaq.metrado.shared.error.BusinessRuleException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class AiServiceConfig {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Bean
	RestClient aiServiceRestClient(RestClient.Builder builder, @Value("${ainnovaq.ai-service.base-url}") String baseUrl) {
		SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
		requestFactory.setConnectTimeout(5_000);
		requestFactory.setReadTimeout(300_000);
		return configure(builder.baseUrl(baseUrl).requestFactory(requestFactory)).build();
	}

	static RestClient.Builder configure(RestClient.Builder builder) {
		return builder.defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
			if (response.getStatusCode().value() == 422) {
				if ("INVALID_PDF".equals(problemCode(response.getBody()))) {
					throw new BusinessRuleException("INVALID_PDF",
							"The file is not a readable PDF with the Precios de Partidas section of the Costos catalog");
				}
				throw new BusinessRuleException("INVALID_DXF", "The file is not a readable DXF drawing");
			}
			throw new AiServiceUnavailableException("ai-service answered " + response.getStatusCode());
		});
	}

	private static String problemCode(InputStream body) {
		try {
			JsonNode code = JSON.readTree(body).get("code");
			return code != null ? code.asString() : null;
		}
		catch (JacksonException ex) {
			return null;
		}
	}

}
