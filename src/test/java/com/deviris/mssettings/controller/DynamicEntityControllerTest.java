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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
		when(dynamicEntityService.list(eq("5"), isNull(), isNull(), isNull(), isNull()))
				.thenReturn(List.of(Map.of("userId", 3, "username", "sam")));

		mockMvc.perform(get("/api/external/v1/entities/5"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].username").value("sam"));
	}

	@Test
	void list_withSearch_passesSearchText() throws Exception {
		when(dynamicEntityService.list(eq("14"), eq("code,name,wgt"), isNull(), isNull(), eq("A10")))
				.thenReturn(List.of(Map.of("code", "A10", "name", "PL 10", "wgt", 78.5)));

		mockMvc.perform(get("/api/external/v1/entities/14")
						.param("fields", "code,name,wgt")
						.param("search", "A10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].code").value("A10"))
				.andExpect(jsonPath("$[0].wgt").value(78.5));
	}

	@Test
	void list_withFields_returnsProjectedRecords() throws Exception {
		when(dynamicEntityService.list(eq("5"), eq("username,email"), isNull(), isNull(), isNull()))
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
		when(dynamicEntityService.list(eq("5"), eq("notAField"), isNull(), isNull(), isNull()))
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

	@Test
	void delete_returnsNoContent() throws Exception {
		mockMvc.perform(delete("/api/external/v1/entities/13/7"))
				.andExpect(status().isNoContent());
		verify(dynamicEntityService).delete("13", "7");
	}

	@Test
	void delete_notAllowed_returns400() throws Exception {
		doThrow(new InvalidRequestException("Records of this form cannot be deleted."))
				.when(dynamicEntityService).delete("5", "3");

		mockMvc.perform(delete("/api/external/v1/entities/5/3"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Records of this form cannot be deleted."));
	}

	@Test
	void bulk_returnsSummary() throws Exception {
		when(dynamicEntityService.bulk(eq("13"), any()))
				.thenReturn(Map.of("created", List.of(21, 22), "updated", 1, "deleted", 0));

		mockMvc.perform(post("/api/external/v1/entities/13/bulk")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"create", List.of(Map.of("markNo", "M1"), Map.of("markNo", "M1")),
								"update", List.of(Map.of("id", 4, "markedQty", 2))))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.created[1]").value(22))
				.andExpect(jsonPath("$.updated").value(1));
	}

	@Test
	void bulk_rowError_returns400WithRowNumber() throws Exception {
		when(dynamicEntityService.bulk(eq("13"), any()))
				.thenThrow(new InvalidRequestException("Row 3: Width must be a number."));

		mockMvc.perform(post("/api/internal/v1/entities/13/bulk")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"create\":[{}]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Row 3: Width must be a number."));
	}
}
