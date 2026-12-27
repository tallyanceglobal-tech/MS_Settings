package com.deviris.mssettings.controller;

import com.deviris.mssettings.exception.ApiExceptionHandler;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.DynamicEntityService;
import com.deviris.mssettings.service.MenuCatalogService;
import com.deviris.mssettings.service.RoleAccessService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DynamicEntityController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ApiExceptionHandler.class)
class DynamicEntityControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockBean
	private DynamicEntityService dynamicEntityService;

	@MockBean
	private RoleAccessService roleAccessService;

	@MockBean
	private MenuCatalogService menuCatalogService;

	@MockBean
	private AuthTokenService authTokenService;

	@Test
	void list_returnsRecords() throws Exception {
		when(dynamicEntityService.list(eq("5"), isNull())).thenReturn(List.of(Map.of("userId", 3, "username", "sam")));

		mockMvc.perform(get("/api/external/v1/entities/5"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].username").value("sam"));
	}

	@Test
	void list_withFields_returnsProjectedRecords() throws Exception {
		when(dynamicEntityService.list("5", "username,email"))
				.thenReturn(List.of(Map.of("username", "sam", "email", "sam@example.com")));

		mockMvc.perform(get("/api/external/v1/entities/5").param("fields", "username,email"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].username").value("sam"))
				.andExpect(jsonPath("$[0].email").value("sam@example.com"))
				.andExpect(jsonPath("$[0].userId").doesNotExist());
	}

	@Test
	void getById_withFields_returnsProjectedRecord() throws Exception {
		when(dynamicEntityService.getById("5", "3", "username,email"))
				.thenReturn(Map.of("username", "sam", "email", "sam@example.com"));

		mockMvc.perform(get("/api/external/v1/entities/5/3").param("fields", "username,email"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("sam"))
				.andExpect(jsonPath("$.email").value("sam@example.com"))
				.andExpect(jsonPath("$.fullname").doesNotExist());
	}

	@Test
	void list_unknownField_returns400() throws Exception {
		when(dynamicEntityService.list("5", "notAField"))
				.thenThrow(new InvalidRequestException("The field 'notAField' is not available."));

		mockMvc.perform(get("/api/external/v1/entities/5").param("fields", "notAField"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("The field 'notAField' is not available."));
	}

	@Test
	void create_returnsCreatedRecord() throws Exception {
		when(dynamicEntityService.create(eq("5"), any())).thenReturn(Map.of("userId", 9, "username", "sam"));

		mockMvc.perform(post("/api/external/v1/entities/5")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("username", "sam"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.userId").value(9));
	}

	@Test
	void create_missingRequired_returns400() throws Exception {
		when(dynamicEntityService.create(eq("5"), any()))
				.thenThrow(new InvalidRequestException("email is required"));

		mockMvc.perform(post("/api/internal/v1/entities/5")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("email is required"));
	}

	@Test
	void update_returnsSavedRecord() throws Exception {
		when(dynamicEntityService.update(eq("6"), eq("12"), any()))
				.thenReturn(Map.of("ledgerId", 12, "name", "Main"));

		mockMvc.perform(put("/api/external/v1/entities/6/12")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("name", "Main"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Main"));
	}
}
