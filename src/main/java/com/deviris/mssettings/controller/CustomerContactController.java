package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.CustomerService;
import com.deviris.mssettings.service.ResponseFieldFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping({
		"/api/internal/v1/customer-contacts",
		"/api/external/v1/customer-contacts"
})
@Tag(name = "Customer Contacts", description = "Standalone customer contact APIs")
public class CustomerContactController {

	@Autowired
	private CustomerService customerService;

	@Autowired
	private ResponseFieldFilter responseFieldFilter;

	@GetMapping
	@Operation(summary = "List customer contacts. Optional customer/site filters, search, and fields=.")
	public ResponseEntity<?> getAll(
			@Parameter(description = "Comma-separated fields to include, e.g. contactId,contactName,emailAddress")
			@RequestParam(required = false) String fields,
			@Parameter(description = "Case-insensitive match on contact name, email, role, or contact id")
			@RequestParam(required = false) String search,
			@RequestParam(required = false) Long custAccountId,
			@RequestParam(required = false) Long customerId,
			@RequestParam(required = false) Long billToCustomerId,
			@RequestParam(required = false) Long custAcctSiteId,
			@RequestParam(required = false) Long siteId,
			@RequestParam(required = false) Long billToSiteId) {
		return listResponse(
				customerService.listContacts(
						firstLong(custAccountId, customerId, billToCustomerId),
						firstLong(custAcctSiteId, siteId, billToSiteId),
						search),
				fields);
	}

	private static Long firstLong(Long... values) {
		if (values == null) {
			return null;
		}
		for (Long value : values) {
			if (value != null) {
				return value;
			}
		}
		return null;
	}

	@GetMapping("/{contactId}")
	@Operation(summary = "Get customer contact by id. Optional fields= keeps only those keys.")
	public ResponseEntity<?> getById(
			@PathVariable Long contactId,
			@Parameter(description = "Comma-separated fields to include, e.g. contactId,contactName,emailAddress")
			@RequestParam(required = false) String fields) {
		return itemResponse(customerService.getContact(contactId), fields);
	}

	private ResponseEntity<?> listResponse(List<?> rows, String fields) {
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(rows);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(rows, fields));
	}

	private ResponseEntity<?> itemResponse(Object row, String fields) {
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(row);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(row, fields));
	}
}
