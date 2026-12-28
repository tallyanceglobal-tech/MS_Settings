package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.BusinessUnit;
import com.deviris.mssettings.service.BusinessUnitService;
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
		"/api/internal/v1/business-units",
		"/api/external/v1/business-units"
})
@Tag(name = "Business Units", description = "Internal and external business unit APIs")
public class BusinessUnitController {

	@Autowired
	private BusinessUnitService businessUnitService;

	@Autowired
	private ResponseFieldFilter responseFieldFilter;

	@GetMapping
	@Operation(summary = "List business units for the signed-in tenant. Optional search= matches orgId OR name. Optional fields= keeps only those keys.")
	public ResponseEntity<?> getAll(
			@Parameter(description = "Optional. Case-insensitive match on orgId OR name.")
			@RequestParam(required = false) String search,
			@Parameter(description = "Comma-separated fields to include, e.g. orgId,name")
			@RequestParam(required = false) String fields) {
		return listResponse(businessUnitService.list(search), fields);
	}

	@GetMapping("/{orgId}")
	@Operation(summary = "Get business unit by orgId. Optional fields= keeps only those keys.")
	public ResponseEntity<?> getById(
			@PathVariable Long orgId,
			@Parameter(description = "Comma-separated fields to include, e.g. orgId,name")
			@RequestParam(required = false) String fields) {
		return itemResponse(businessUnitService.getByOrgId(orgId), fields);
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

	private ResponseEntity<?> listResponse(List<BusinessUnit> units, String fields) {
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(units);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(units, fields));
	}

	private ResponseEntity<?> itemResponse(BusinessUnit unit, String fields) {
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(unit);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(unit, fields));
	}
}
