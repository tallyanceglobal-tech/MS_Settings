package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.BusinessUnit;
import com.deviris.mssettings.exception.ApiExceptionHandler;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.BusinessUnitService;
import com.deviris.mssettings.service.MenuCatalogService;
import com.deviris.mssettings.service.ResponseFieldFilter;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BusinessUnitController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ApiExceptionHandler.class, ResponseFieldFilter.class })
class BusinessUnitControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockBean
	private BusinessUnitService businessUnitService;

	@MockBean
	private AuthTokenService authTokenService;

	@MockBean
	private RoleAccessService roleAccessService;

	@MockBean
	private MenuCatalogService menuCatalogService;

	@Test
	void getAll_internal() throws Exception {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(1L);
		unit.setName("HQ");
		when(businessUnitService.list(isNull())).thenReturn(List.of(unit));

		mockMvc.perform(get("/api/internal/v1/business-units"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].orgId").value(1))
				.andExpect(jsonPath("$[0].name").value("HQ"));
	}

	@Test
	void getAll_searchAndFields() throws Exception {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(12345L);
		unit.setName("Tallyance");
		unit.setBuCode("TL");
		when(businessUnitService.list("123")).thenReturn(List.of(unit));

		mockMvc.perform(get("/api/external/v1/business-units")
						.param("search", "123")
						.param("fields", "orgId,name"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].orgId").value(12345))
				.andExpect(jsonPath("$[0].name").value("Tallyance"))
				.andExpect(jsonPath("$[0].buCode").doesNotExist());
	}

	@Test
	void getAll_unknownField_returns400() throws Exception {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(1L);
		unit.setName("HQ");
		when(businessUnitService.list(isNull())).thenReturn(List.of(unit));

		mockMvc.perform(get("/api/external/v1/business-units").param("fields", "notAField"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void getById_external() throws Exception {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(2L);
		unit.setName("Branch");
		when(businessUnitService.getByOrgId(2L)).thenReturn(unit);

		mockMvc.perform(get("/api/external/v1/business-units/2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Branch"));
	}

	@Test
	void getById_fields() throws Exception {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(2L);
		unit.setName("Branch");
		unit.setBuCode("BR");
		when(businessUnitService.getByOrgId(2L)).thenReturn(unit);

		mockMvc.perform(get("/api/external/v1/business-units/2").param("fields", "orgId,name"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.orgId").value(2))
				.andExpect(jsonPath("$.name").value("Branch"))
				.andExpect(jsonPath("$.buCode").doesNotExist());
	}

	@Test
	void getById_notFound() throws Exception {
		when(businessUnitService.getByOrgId(99L))
				.thenThrow(new ResourceNotFoundException("Business unit not found for orgId=99"));

		mockMvc.perform(get("/api/internal/v1/business-units/99"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Business unit not found for orgId=99"));
	}

	@Test
	void create_internal() throws Exception {
		BusinessUnit request = new BusinessUnit();
		request.setName("New");
		request.setBuCode("N1");

		BusinessUnit created = new BusinessUnit();
		created.setOrgId(5L);
		created.setName("New");
		created.setBuCode("N1");
		when(businessUnitService.create(any(BusinessUnit.class))).thenReturn(created);

		mockMvc.perform(post("/api/internal/v1/business-units")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.orgId").value(5))
				.andExpect(jsonPath("$.buCode").value("N1"));
	}

	@Test
	void update_external() throws Exception {
		BusinessUnit request = new BusinessUnit();
		request.setName("Updated");

		BusinessUnit updated = new BusinessUnit();
		updated.setOrgId(5L);
		updated.setName("Updated");
		when(businessUnitService.update(eq(5L), any(BusinessUnit.class))).thenReturn(updated);

		mockMvc.perform(put("/api/external/v1/business-units/5")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Updated"));
	}
}
