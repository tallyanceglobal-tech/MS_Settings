package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.BusinessUnit;
import com.deviris.mssettings.service.BusinessUnitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({
		"/api/internal/v1/business-units",
		"/api/external/v1/business-units"
})
@Tag(name = "Business Units", description = "Internal and external business unit APIs")
public class BusinessUnitController {

	@Autowired
	private BusinessUnitService businessUnitService;

	@GetMapping
	@Operation(summary = "List business units")
	public ResponseEntity<List<BusinessUnit>> getAll() {
		return ResponseEntity.ok(businessUnitService.getAll());
	}

	@GetMapping("/{orgId}")
	@Operation(summary = "Get business unit by orgId")
	public ResponseEntity<BusinessUnit> getById(@PathVariable Long orgId) {
		return ResponseEntity.ok(businessUnitService.getByOrgId(orgId));
	}

	@PostMapping
	@Operation(summary = "Create business unit")
	public ResponseEntity<BusinessUnit> create(@RequestBody BusinessUnit request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(businessUnitService.create(request));
	}

	@PutMapping("/{orgId}")
	@Operation(summary = "Update business unit")
	public ResponseEntity<BusinessUnit> update(@PathVariable Long orgId, @RequestBody BusinessUnit request) {
		return ResponseEntity.ok(businessUnitService.update(orgId, request));
	}
}
