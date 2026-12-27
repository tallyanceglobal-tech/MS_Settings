package com.deviris.mssettings.controller;

import com.deviris.mssettings.exception.ApiExceptionHandler;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.MenuCatalogService;
import com.deviris.mssettings.service.ResponseFieldFilter;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.UiConfigCacheService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UiConfigController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ApiExceptionHandler.class, ResponseFieldFilter.class })
class UiConfigControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private UiConfigCacheService uiConfigCacheService;

	@MockBean
	private RoleAccessService roleAccessService;

	@MockBean
	private MenuCatalogService menuCatalogService;

	@MockBean
	private AuthTokenService authTokenService;

	@Test
	void getUiConfig_returnsCachedEntities() throws Exception {
		when(uiConfigCacheService.getUiConfig(null, null)).thenReturn(List.of(Map.of(
				"configEntityId", 5,
				"name", "User",
				"entityName", "WorkOrder")));

		mockMvc.perform(get("/api/external/v1/ui-config"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].name").value("User"));
	}

	@Test
	void getUiConfig_withFields_returnsOnlyRequestedKeys() throws Exception {
		when(uiConfigCacheService.getUiConfig(null, null)).thenReturn(List.of(Map.of(
				"configEntityId", 5,
				"name", "User",
				"entityName", "WorkOrder")));

		mockMvc.perform(get("/api/external/v1/ui-config").param("fields", "entityName,name"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].entityName").value("WorkOrder"))
				.andExpect(jsonPath("$[0].name").value("User"))
				.andExpect(jsonPath("$[0].configEntityId").doesNotExist());
	}

	@Test
	void putUiConfig_rebuildsRedisFromDatabase() throws Exception {
		when(uiConfigCacheService.refreshFromDatabase()).thenReturn(true);

		mockMvc.perform(put("/api/internal/v1/ui-config"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.key").value("ui-config:all"))
				.andExpect(jsonPath("$.written").value(true))
				.andExpect(jsonPath("$.source").value("database"));

		verify(uiConfigCacheService).refreshFromDatabase();
	}
}
