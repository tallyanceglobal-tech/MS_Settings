package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.CustAcctContact;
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

@WebMvcTest(CustomerContactController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ApiExceptionHandler.class, ResponseFieldFilter.class })
class CustomerContactControllerTest {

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
	void getAll_external() throws Exception {
		CustAcctContact contact = new CustAcctContact();
		contact.setContactId(8L);
		contact.setContactName("Pat");
		contact.setEmailAddress("pat@example.com");
		when(customerService.listContacts(null, null, null)).thenReturn(List.of(contact));

		mockMvc.perform(get("/api/external/v1/customer-contacts"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].contactName").value("Pat"))
				.andExpect(jsonPath("$[0].emailAddress").value("pat@example.com"));
	}

	@Test
	void getAll_filtersByCustomerAndSite() throws Exception {
		CustAcctContact contact = new CustAcctContact();
		contact.setContactId(8L);
		contact.setCustAccountId(3L);
		contact.setCustAcctSiteId(1L);
		contact.setContactName("Pat");
		when(customerService.listContacts(3L, 1L, null)).thenReturn(List.of(contact));

		mockMvc.perform(get("/api/external/v1/customer-contacts")
						.param("custAccountId", "3")
						.param("custAcctSiteId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].contactName").value("Pat"));
	}

	@Test
	void getById_fieldsProjection() throws Exception {
		CustAcctContact contact = new CustAcctContact();
		contact.setContactId(8L);
		contact.setContactName("Pat");
		contact.setEmailAddress("pat@example.com");
		when(customerService.getContact(8L)).thenReturn(contact);

		mockMvc.perform(get("/api/internal/v1/customer-contacts/8").param("fields", "contactName"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contactName").value("Pat"))
				.andExpect(jsonPath("$.emailAddress").doesNotExist());
	}

	@Test
	void getById_notFound() throws Exception {
		when(customerService.getContact(404L))
				.thenThrow(new ResourceNotFoundException("Customer contact not found for id=404"));

		mockMvc.perform(get("/api/external/v1/customer-contacts/404"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Customer contact not found for id=404"));
	}
}
