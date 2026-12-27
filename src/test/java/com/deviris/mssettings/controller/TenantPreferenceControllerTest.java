package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.TenantPreference;
import com.deviris.mssettings.exception.ApiExceptionHandler;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.MenuCatalogService;
import com.deviris.mssettings.service.ResponseFieldFilter;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.TenantPreferenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TenantPreferenceController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ApiExceptionHandler.class, ResponseFieldFilter.class })
class TenantPreferenceControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private TenantPreferenceService tenantPreferenceService;

	@MockBean
	private RoleAccessService roleAccessService;

	@MockBean
	private MenuCatalogService menuCatalogService;

	@MockBean
	private AuthTokenService authTokenService;

	@BeforeEach
	void currentTenant() {
		when(roleAccessService.resolveTenantIdForCurrentUser()).thenReturn(200L);
	}

	@Test
	void getCurrentTenant_internal() throws Exception {
		when(tenantPreferenceService.getByTenantId(200L)).thenReturn(sample(200L));

		mockMvc.perform(get("/api/internal/v1/tenant-preferences"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tenantId").value(200))
				.andExpect(jsonPath("$.conversionType").value("Corporate"))
				.andExpect(jsonPath("$.appUrl").value("dev.tallyance.com"));
	}

	@Test
	void getByQueryTenantId_external() throws Exception {
		when(tenantPreferenceService.getByTenantId(200L)).thenReturn(sample(200L));

		mockMvc.perform(get("/api/external/v1/tenant-preferences").param("tenantId", "200"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tenantId").value(200))
				.andExpect(jsonPath("$.tenantEnvIdentifier").value("DEV"));
	}

	@Test
	void getById_internal() throws Exception {
		when(tenantPreferenceService.getByTenantId(200L)).thenReturn(sample(200L));

		mockMvc.perform(get("/api/internal/v1/tenant-preferences/200"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tenantId").value(200));
	}

	@Test
	void getById_otherTenantForbidden() throws Exception {
		mockMvc.perform(get("/api/internal/v1/tenant-preferences/99"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("You can only access the signed-in user's tenant."));
	}

	@Test
	void get_withFields_returnsOnlyRequestedKeys() throws Exception {
		when(tenantPreferenceService.getByTenantId(200L)).thenReturn(sample(200L));

		mockMvc.perform(get("/api/external/v1/tenant-preferences").param("fields", "tenantId,appUrl"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tenantId").value(200))
				.andExpect(jsonPath("$.appUrl").value("dev.tallyance.com"))
				.andExpect(jsonPath("$.conversionType").doesNotExist());
	}

	@Test
	void getById_notFound() throws Exception {
		when(tenantPreferenceService.getByTenantId(200L))
				.thenThrow(new ResourceNotFoundException("Tenant preference not found for tenantId=200"));

		mockMvc.perform(get("/api/internal/v1/tenant-preferences/200"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Tenant preference not found for tenantId=200"));
	}

	private static TenantPreference sample(Long tenantId) {
		TenantPreference row = new TenantPreference();
		row.setTenantId(tenantId);
		row.setConversionType("Corporate");
		row.setAppUrl("dev.tallyance.com");
		row.setTenantEnvIdentifier("DEV");
		return row;
	}
}
