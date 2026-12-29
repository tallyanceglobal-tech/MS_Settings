package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.CoreCurrency;
import com.deviris.mssettings.exception.ApiExceptionHandler;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.CoreCurrencyService;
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

@WebMvcTest(CoreCurrencyController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ApiExceptionHandler.class, ResponseFieldFilter.class })
class CoreCurrencyControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private CoreCurrencyService coreCurrencyService;

	@MockBean
	private AuthTokenService authTokenService;

	@MockBean
	private RoleAccessService roleAccessService;

	@MockBean
	private MenuCatalogService menuCatalogService;

	@Test
	void getAll_fieldsProjection() throws Exception {
		CoreCurrency currency = new CoreCurrency();
		currency.setCurrencyId(1L);
		currency.setCurrencyCode("usd");
		currency.setCurrencyName("us dollar");
		currency.setSymbol("$");
		when(coreCurrencyService.list(null, null, null)).thenReturn(List.of(currency));

		mockMvc.perform(get("/api/external/v1/currencies").param("fields", "currencyCode,currencyName"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].currencyCode").value("usd"))
				.andExpect(jsonPath("$[0].currencyName").value("us dollar"))
				.andExpect(jsonPath("$[0].symbol").doesNotExist());
	}

	@Test
	void getByCode_internal() throws Exception {
		CoreCurrency currency = new CoreCurrency();
		currency.setCurrencyCode("usd");
		currency.setCurrencyName("us dollar");
		when(coreCurrencyService.getByCurrencyCode("usd")).thenReturn(currency);

		mockMvc.perform(get("/api/internal/v1/currencies/usd"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.currencyName").value("us dollar"));
	}

	@Test
	void getByCode_notFound() throws Exception {
		when(coreCurrencyService.getByCurrencyCode("zzz"))
				.thenThrow(new ResourceNotFoundException("Currency not found for code=zzz"));

		mockMvc.perform(get("/api/external/v1/currencies/zzz"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Currency not found for code=zzz"));
	}
}
