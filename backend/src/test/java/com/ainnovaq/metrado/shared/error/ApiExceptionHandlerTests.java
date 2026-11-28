package com.ainnovaq.metrado.shared.error;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = ApiExceptionHandlerTests.ProbeController.class)
@Import(ApiExceptionHandlerTests.ProbeController.class)
@WithMockUser
class ApiExceptionHandlerTests {

	@Autowired
	MockMvc mvc;

	@Test
	void notFoundIsProblemDetail404() throws Exception {
		mvc.perform(get("/probe/missing"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
			.andExpect(jsonPath("$.detail").value("Project 7 not found"));
	}

	@Test
	void businessRuleIs422WithItsCode() throws Exception {
		mvc.perform(get("/probe/rule"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("TAKEOFF_NOT_APPROVED"));
	}

	@Test
	void invalidBodyListsFieldErrors() throws Exception {
		mvc.perform(post("/probe/validate").with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("name"));
	}

	@Test
	void unexpectedErrorHidesInternalMessage() throws Exception {
		mvc.perform(get("/probe/boom"))
			.andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
			.andExpect(content().string(not(containsString("secret"))));
	}

	@Test
	void accessDeniedStaysForbidden() throws Exception {
		mvc.perform(get("/probe/denied")).andExpect(status().isForbidden());
	}

	record NameRequest(@NotBlank String name) {
	}

	@RestController
	static class ProbeController {

		@GetMapping("/probe/missing")
		void missing() {
			throw new ResourceNotFoundException("Project", 7);
		}

		@GetMapping("/probe/rule")
		void rule() {
			throw new BusinessRuleException("TAKEOFF_NOT_APPROVED", "The takeoff must be approved first");
		}

		@PostMapping("/probe/validate")
		void validate(@Valid @RequestBody NameRequest request) {
		}

		@GetMapping("/probe/boom")
		void boom() {
			throw new IllegalStateException("secret connection string");
		}

		@GetMapping("/probe/denied")
		void denied() {
			throw new AccessDeniedException("no");
		}

	}

}
