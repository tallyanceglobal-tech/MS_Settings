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
		"/api/internal/v1/customer-sites",
		"/api/external/v1/customer-sites"
})
@Tag(name = "Customer Sites", description = "Standalone customer site APIs")
public class CustomerSiteController {

	@Autowired
	private CustomerService customerService;

	@Autowired
	private ResponseFieldFilter responseFieldFilter;

	@GetMapping
	@Operation(summary = "List customer sites. Optional custAccountId (or customerId / billToCustomerId), search, and fields=.")
	public ResponseEntity<?> getAll(
			@Parameter(description = "Comma-separated fields to include, e.g. custAcctSiteId,siteName,custAccountId")
			@RequestParam(required = false) String fields,
			@Parameter(description = "Case-insensitive match on site name, site number, purpose, or site id")
			@RequestParam(required = false) String search,
			@RequestParam(required = false) Long custAccountId,
			@RequestParam(required = false) Long customerId,
			@RequestParam(required = false) Long billToCustomerId) {
		return listResponse(customerService.listSites(firstLong(custAccountId, customerId, billToCustomerId), search), fields);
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

	@GetMapping("/{siteId}")
	@Operation(summary = "Get customer site by id. Optional fields= keeps only those keys.")
	public ResponseEntity<?> getById(
			@PathVariable Long siteId,
			@Parameter(description = "Comma-separated fields to include, e.g. custAcctSiteId,siteName,custAccountId")
			@RequestParam(required = false) String fields) {
		return itemResponse(customerService.getSite(siteId), fields);
	}

	@GetMapping("/{siteId}/account")
	@Operation(summary = "Get customer account by customer site id (FK). Optional fields= keeps only those keys.")
	public ResponseEntity<?> getAccountBySiteId(
			@PathVariable Long siteId,
			@Parameter(description = "Comma-separated fields to include, e.g. custAccountId,accountNumber,accountName")
			@RequestParam(required = false) String fields) {
		return itemResponse(customerService.getCustomerAccountBySiteId(siteId), fields);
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
