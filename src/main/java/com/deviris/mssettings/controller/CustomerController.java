package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.service.CustomerService;
import com.deviris.mssettings.service.ResponseFieldFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping({
		"/api/internal/v1/customers",
		"/api/external/v1/customers"
})
@Tag(name = "Customers", description = "Internal and external customer (cust_accounts) APIs")
public class CustomerController {

	@Autowired
	private CustomerService customerService;

	@Autowired
	private ResponseFieldFilter responseFieldFilter;

	@GetMapping
	@Operation(summary = "List customers. Optional search, custAccountId, accountNumber, and fields=.")
	public ResponseEntity<?> getAll(
			@Parameter(description = "Comma-separated fields to include, e.g. custAccountId,accountNumber,accountName")
			@RequestParam(required = false) String fields,
			@Parameter(description = "Case-insensitive match on account number, account name, or customer id")
			@RequestParam(required = false) String search,
			@RequestParam(required = false) Long custAccountId,
			@RequestParam(required = false) String accountNumber) {
		return listResponse(customerService.listCustomers(search, custAccountId, accountNumber), fields);
	}

	@GetMapping("/{customerId}")
	@Operation(summary = "Get customer by id. Optional fields= keeps only those keys.")
	public ResponseEntity<?> getById(
			@PathVariable Long customerId,
			@Parameter(description = "Comma-separated fields to include, e.g. custAccountId,accountNumber,accountName")
			@RequestParam(required = false) String fields) {
		return itemResponse(customerService.getCustomer(customerId), fields);
	}

	@PostMapping
	@Operation(summary = "Create customer")
	public ResponseEntity<CustAccount> create(@RequestBody CustAccount request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(customerService.createCustomer(request));
	}

	@PutMapping("/{customerId}")
	@Operation(summary = "Update customer")
	public ResponseEntity<CustAccount> update(@PathVariable Long customerId, @RequestBody CustAccount request) {
		return ResponseEntity.ok(customerService.updateCustomer(customerId, request));
	}

	@GetMapping("/{customerId}/sites")
	@Operation(summary = "Get customer sites by customer id (FK cust_account_id). Optional fields= keeps only those keys.")
	public ResponseEntity<?> getSitesByCustomerId(
			@PathVariable Long customerId,
			@Parameter(description = "Comma-separated fields to include, e.g. custAcctSiteId,siteName")
			@RequestParam(required = false) String fields) {
		return listResponse(customerService.getSitesByCustomerId(customerId), fields);
	}

	@GetMapping("/{customerId}/contacts")
	@Operation(summary = "Get customer contacts by customer id (FK cust_account_id). Optional fields= keeps only those keys.")
	public ResponseEntity<?> getContactsByCustomerId(
			@PathVariable Long customerId,
			@Parameter(description = "Comma-separated fields to include, e.g. contactId,contactName,emailAddress")
			@RequestParam(required = false) String fields) {
		return listResponse(customerService.getContactsByCustomerId(customerId), fields);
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
