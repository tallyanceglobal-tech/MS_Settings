package com.deviris.mssettings.controller;

import com.deviris.mssettings.dto.LookupTypeResponse;
import com.deviris.mssettings.dto.LookupTypeWriteRequest;
import com.deviris.mssettings.dto.LookupTypesResponse;
import com.deviris.mssettings.dto.LookupValueResponse;
import com.deviris.mssettings.dto.LookupValueWriteRequest;
import com.deviris.mssettings.dto.LookupValuesResponse;
import com.deviris.mssettings.exception.ApiExceptionHandler;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.CoreLookupValueService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ CoreLookupValueController.class, LookupTypeController.class })
@AutoConfigureMockMvc(addFilters = false)
@Import(ApiExceptionHandler.class)
class CoreLookupValueControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockBean
	private CoreLookupValueService coreLookupValueService;

	@MockBean
	private AuthTokenService authTokenService;

	@MockBean
	private RoleAccessService roleAccessService;

	@MockBean
	private MenuCatalogService menuCatalogService;

	@Test
	void listTypes_internal() throws Exception {
		LookupTypeResponse type = new LookupTypeResponse(
				"ACCOUNTING_ENTRY_STATUS", "Accounting Entry status", "Accounting Entry status", true, 5);
		when(coreLookupValueService.listTypes(isNull(), eq(1), eq(500)))
				.thenReturn(new LookupTypesResponse(1, 500, 1, 1, List.of(type)));

		mockMvc.perform(get("/api/internal/v1/lookup-types"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data[0].lookupType").value("ACCOUNTING_ENTRY_STATUS"))
				.andExpect(jsonPath("$.data[0].valueCount").value(5));
	}

	@Test
	void createType_internal() throws Exception {
		LookupTypeWriteRequest request = new LookupTypeWriteRequest();
		request.setLookupType("PAYMENT_MODE");
		request.setLookupName("Payment Mode");
		request.setPurpose("Payment Mode");
		LookupTypeResponse created = new LookupTypeResponse("PAYMENT_MODE", "Payment Mode", "Payment Mode", true, 0);
		when(coreLookupValueService.createType(any(LookupTypeWriteRequest.class))).thenReturn(created);

		mockMvc.perform(post("/api/internal/v1/lookup-types")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lookupType").value("PAYMENT_MODE"))
				.andExpect(jsonPath("$.lookupName").value("Payment Mode"))
				.andExpect(jsonPath("$.valueCount").value(0));
	}

	@Test
	void getValues_external() throws Exception {
		LookupValueResponse row = new LookupValueResponse();
		row.setLookupCode("Y");
		row.setMeaning("Yes");
		LookupValuesResponse payload = new LookupValuesResponse("YES_NO", 1, 20, 1, 1, List.of(row));
		payload.setLookupName("Yes No");
		payload.setEditable(true);
		when(coreLookupValueService.getByLookupType(eq("YES_NO"), isNull(), eq(1), eq(20), isNull()))
				.thenReturn(payload);

		mockMvc.perform(get("/api/external/v1/lookup-values").param("lookupType", "YES_NO"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lookupType").value("YES_NO"))
				.andExpect(jsonPath("$.data[0].lookupCode").value("Y"))
				.andExpect(jsonPath("$.data[0].meaning").value("Yes"));
	}

	@Test
	void getValues_anyLookupType() throws Exception {
		LookupValueResponse row = new LookupValueResponse();
		row.setLookupCode("ERROR");
		row.setMeaning("Error");
		when(coreLookupValueService.getByLookupType(eq("ACCOUNTING_ENTRY_STATUS"), isNull(), eq(1), eq(20), isNull()))
				.thenReturn(new LookupValuesResponse("ACCOUNTING_ENTRY_STATUS", 1, 20, 1, 1, List.of(row)));

		mockMvc.perform(get("/api/internal/v1/lookup-values").param("lookupType", "ACCOUNTING_ENTRY_STATUS"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lookupType").value("ACCOUNTING_ENTRY_STATUS"))
				.andExpect(jsonPath("$.data[0].lookupCode").value("ERROR"));
	}

	@Test
	void getValues_lookupTypeAlias() throws Exception {
		when(coreLookupValueService.getByLookupType(eq("YES_NO"), isNull(), eq(1), eq(20), isNull()))
				.thenReturn(new LookupValuesResponse("YES_NO", 1, 20, 0, 0, List.of()));

		mockMvc.perform(get("/api/external/v1/lookup-values").param("lookup_type", "YES_NO"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lookupType").value("YES_NO"));
	}

	@Test
	void createValue_internal() throws Exception {
		LookupValueWriteRequest request = new LookupValueWriteRequest();
		request.setLookupType("YES_NO");
		request.setLookupCode("M");
		request.setMeaning("Maybe");
		request.setDescription("Maybe");
		request.setLanguage("US");
		request.setApplicationId(3L);

		LookupValueResponse created = new LookupValueResponse();
		created.setLookupValueId(22L);
		created.setLookupCode("M");
		when(coreLookupValueService.createValue(any(LookupValueWriteRequest.class))).thenReturn(created);

		mockMvc.perform(post("/api/internal/v1/lookup-values")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lookupValueId").value(22))
				.andExpect(jsonPath("$.lookupCode").value("M"));
	}

	@Test
	void updateValue_external() throws Exception {
		LookupValueWriteRequest request = new LookupValueWriteRequest();
		request.setMeaning("Updated");
		request.setDescription("Updated");
		request.setLanguage("US");
		request.setApplicationId(3L);
		request.setLookupCode("Y");

		LookupValueResponse updated = new LookupValueResponse();
		updated.setLookupValueId(11L);
		updated.setMeaning("Updated");
		when(coreLookupValueService.updateValue(eq(11L), any(LookupValueWriteRequest.class))).thenReturn(updated);

		mockMvc.perform(put("/api/external/v1/lookup-values/11")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.meaning").value("Updated"));
	}
}
