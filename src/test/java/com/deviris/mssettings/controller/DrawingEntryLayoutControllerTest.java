package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.DrawingEntryLayout;
import com.deviris.mssettings.exception.ApiExceptionHandler;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.DrawingEntryLayoutService;
import com.deviris.mssettings.service.MenuCatalogService;
import com.deviris.mssettings.service.ResponseFieldFilter;
import com.deviris.mssettings.service.RoleAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DrawingEntryLayoutController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ApiExceptionHandler.class, ResponseFieldFilter.class })
class DrawingEntryLayoutControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private DrawingEntryLayoutService drawingEntryLayoutService;

	@MockBean
	private AuthTokenService authTokenService;

	@MockBean
	private RoleAccessService roleAccessService;

	@MockBean
	private MenuCatalogService menuCatalogService;

	@Test
	void resolve_returnsColumns() throws Exception {
		DrawingEntryLayout row = new DrawingEntryLayout();
		row.setFieldName("markWeight");
		row.setLabel("Mark Length");
		row.setSection("ROW");
		when(drawingEntryLayoutService.resolve("ERECTION", "METER")).thenReturn(List.of(row));

		mockMvc.perform(get("/api/external/v1/drawing-entry-layout")
						.param("dataModule", "ERECTION").param("uomKind", "METER"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].fieldName").value("markWeight"))
				.andExpect(jsonPath("$[0].label").value("Mark Length"));
	}

	@Test
	void resolve_requiresDataModule() throws Exception {
		mockMvc.perform(get("/api/external/v1/drawing-entry-layout"))
				.andExpect(status().isBadRequest());
	}
}
