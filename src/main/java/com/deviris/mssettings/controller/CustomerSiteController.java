package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({
		"/api/internal/v1/customer-sites",
		"/api/external/v1/customer-sites"
})
@Tag(name = "Customer Sites", description = "Lookup customer account from site id via FK")
public class CustomerSiteController {

	@Autowired
	private CustomerService customerService;

	@GetMapping("/{siteId}/account")
	@Operation(summary = "Get customer account by customer site id (FK)")
	public ResponseEntity<CustAccount> getAccountBySiteId(@PathVariable Long siteId) {
		return ResponseEntity.ok(customerService.getCustomerAccountBySiteId(siteId));
	}
}
