package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.entity.CustAcctSite;
import com.deviris.mssettings.exception.ApiExceptionHandler;
import com.deviris.mssettings.entity.CustAcctContact;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.CustomerService;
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
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CustomerController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ApiExceptionHandler.class, ResponseFieldFilter.class })
class CustomerControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockBean
	private CustomerService customerService;

	@MockBean
	private AuthTokenService authTokenService;

	@MockBean
	private RoleAccessService roleAccessService;

	@MockBean
	private MenuCatalogService menuCatalogService;

	@Test
	void getAll_external() throws Exception {
		CustAccount account = new CustAccount();
		account.setCustAccountId(1L);
		account.setAccountNumber("C-1001");
		when(customerService.listCustomers(null, null, null)).thenReturn(List.of(account));

		mockMvc.perform(get("/api/external/v1/customers"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].accountNumber").value("C-1001"));
	}

	@Test
	void getById_internal() throws Exception {
		CustAccount account = new CustAccount();
		account.setCustAccountId(2L);
		account.setAccountName("Acme");
		when(customerService.getCustomer(2L)).thenReturn(account);

		mockMvc.perform(get("/api/internal/v1/customers/2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accountName").value("Acme"));
	}

	@Test
	void create_requiresBody() throws Exception {
		CustAccount request = new CustAccount();
		request.setAccountNumber("C-9");
		request.setAccountName("Nine");

		CustAccount created = new CustAccount();
		created.setCustAccountId(9L);
		created.setAccountNumber("C-9");
		created.setAccountName("Nine");
		when(customerService.createCustomer(any(CustAccount.class))).thenReturn(created);

		mockMvc.perform(post("/api/internal/v1/customers")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.custAccountId").value(9));
	}

	@Test
	void create_badRequestWhenServiceRejects() throws Exception {
		CustAccount request = new CustAccount();
		request.setAccountName("Missing number");
		when(customerService.createCustomer(any(CustAccount.class)))
				.thenThrow(new com.deviris.mssettings.exception.InvalidRequestException("accountNumber is required"));

		mockMvc.perform(post("/api/external/v1/customers")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("accountNumber is required"));
	}

	@Test
	void update_internal() throws Exception {
		CustAccount request = new CustAccount();
		request.setAccountName("Updated");

		CustAccount updated = new CustAccount();
		updated.setCustAccountId(3L);
		updated.setAccountName("Updated");
		when(customerService.updateCustomer(eq(3L), any(CustAccount.class))).thenReturn(updated);

		mockMvc.perform(put("/api/internal/v1/customers/3")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accountName").value("Updated"));
	}

	@Test
	void getSitesByCustomerId() throws Exception {
		CustAcctSite site = new CustAcctSite();
		site.setCustAcctSiteId(10L);
		site.setCustAccountId(3L);
		site.setSiteName("Main Site");
		when(customerService.getSitesByCustomerId(3L)).thenReturn(List.of(site));

		mockMvc.perform(get("/api/internal/v1/customers/3/sites"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].siteName").value("Main Site"))
				.andExpect(jsonPath("$[0].custAccountId").value(3));
	}

	@Test
	void getSitesByCustomerId_notFound() throws Exception {
		when(customerService.getSitesByCustomerId(404L))
				.thenThrow(new com.deviris.mssettings.exception.ResourceNotFoundException("Customer not found for id=404"));

		mockMvc.perform(get("/api/external/v1/customers/404/sites"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Customer not found for id=404"));
	}

	@Test
	void getAll_fieldsProjection() throws Exception {
		CustAccount account = new CustAccount();
		account.setCustAccountId(1L);
		account.setAccountNumber("C-1001");
		account.setAccountName("Acme");
		when(customerService.listCustomers(null, null, null)).thenReturn(List.of(account));

		mockMvc.perform(get("/api/external/v1/customers").param("fields", "accountNumber,accountName"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].accountNumber").value("C-1001"))
				.andExpect(jsonPath("$[0].accountName").value("Acme"))
				.andExpect(jsonPath("$[0].custAccountId").doesNotExist());
	}

	@Test
	void getContactsByCustomerId() throws Exception {
		CustAcctContact contact = new CustAcctContact();
		contact.setContactId(8L);
		contact.setCustAccountId(3L);
		contact.setContactName("Pat");
		when(customerService.getContactsByCustomerId(3L)).thenReturn(List.of(contact));

		mockMvc.perform(get("/api/internal/v1/customers/3/contacts"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].contactName").value("Pat"))
				.andExpect(jsonPath("$[0].custAccountId").value(3));
	}

	@Test
	void update_notFound() throws Exception {
		when(customerService.updateCustomer(eq(404L), any(CustAccount.class)))
				.thenThrow(new com.deviris.mssettings.exception.ResourceNotFoundException("Customer not found for id=404"));

		mockMvc.perform(put("/api/internal/v1/customers/404")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("accountName", "x"))))
				.andExpect(status().isNotFound());
	}
}
