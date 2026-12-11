package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.entity.CustAcctSite;
import com.deviris.mssettings.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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

	@GetMapping
	@Operation(summary = "List customers")
	public ResponseEntity<List<CustAccount>> getAll() {
		return ResponseEntity.ok(customerService.getAllCustomers());
	}

	@GetMapping("/{customerId}")
	@Operation(summary = "Get customer by id")
	public ResponseEntity<CustAccount> getById(@PathVariable Long customerId) {
		return ResponseEntity.ok(customerService.getCustomer(customerId));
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
	@Operation(summary = "Get customer sites by customer id (FK cust_account_id)")
	public ResponseEntity<List<CustAcctSite>> getSitesByCustomerId(@PathVariable Long customerId) {
		return ResponseEntity.ok(customerService.getSitesByCustomerId(customerId));
	}
}
