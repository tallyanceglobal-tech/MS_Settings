package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.entity.CustAcctSite;
import com.deviris.mssettings.exception.ApiExceptionHandler;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.CustomerService;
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

@WebMvcTest(CustomerSiteController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ApiExceptionHandler.class, ResponseFieldFilter.class })
class CustomerSiteControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private CustomerService customerService;

	@MockBean
	private AuthTokenService authTokenService;

	@MockBean
	private RoleAccessService roleAccessService;

	@MockBean
	private MenuCatalogService menuCatalogService;

	@Test
	void getAll_internal() throws Exception {
		CustAcctSite site = new CustAcctSite();
		site.setCustAcctSiteId(1L);
		site.setCustAccountId(3L);
		site.setSiteName("HYD");
		when(customerService.listSites(null, null)).thenReturn(List.of(site));

		mockMvc.perform(get("/api/internal/v1/customer-sites"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].siteName").value("HYD"))
				.andExpect(jsonPath("$[0].custAccountId").value(3));
	}

	@Test
	void getAll_filtersByCustomer() throws Exception {
		CustAcctSite site = new CustAcctSite();
		site.setCustAcctSiteId(1L);
		site.setCustAccountId(3L);
		site.setSiteName("HYD");
		when(customerService.listSites(3L, null)).thenReturn(List.of(site));

		mockMvc.perform(get("/api/external/v1/customer-sites").param("custAccountId", "3"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].siteName").value("HYD"))
				.andExpect(jsonPath("$[0].custAccountId").value(3));
	}

	@Test
	void getById_fieldsProjection() throws Exception {
		CustAcctSite site = new CustAcctSite();
		site.setCustAcctSiteId(1L);
		site.setCustAccountId(3L);
		site.setSiteName("HYD");
		when(customerService.getSite(1L)).thenReturn(site);

		mockMvc.perform(get("/api/external/v1/customer-sites/1").param("fields", "siteName"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.siteName").value("HYD"))
				.andExpect(jsonPath("$.custAcctSiteId").doesNotExist());
	}

	@Test
	void getAccountBySiteId_external() throws Exception {
		CustAccount account = new CustAccount();
		account.setCustAccountId(7L);
		account.setAccountNumber("C-7");
		when(customerService.getCustomerAccountBySiteId(15L)).thenReturn(account);

		mockMvc.perform(get("/api/external/v1/customer-sites/15/account"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.custAccountId").value(7))
				.andExpect(jsonPath("$.accountNumber").value("C-7"));
	}

	@Test
	void getAccountBySiteId_notFound() throws Exception {
		when(customerService.getCustomerAccountBySiteId(404L))
				.thenThrow(new ResourceNotFoundException("Customer site not found for id=404"));

		mockMvc.perform(get("/api/internal/v1/customer-sites/404/account"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Customer site not found for id=404"));
	}
}
