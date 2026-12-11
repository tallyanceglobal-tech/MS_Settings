package com.deviris.mssettings.controller;

import com.deviris.mssettings.dto.LookupValuesResponse;
import com.deviris.mssettings.service.CoreLookupValueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({
		"/api/internal/v1/lookup-values",
		"/api/external/v1/lookup-values"
})
@Tag(name = "Lookup Values", description = "GET core_lookup_values by lookupType with optional field projection and pagination")
public class CoreLookupValueController {

	@Autowired
	private CoreLookupValueService coreLookupValueService;

	@GetMapping
	@Operation(summary = "Get lookup values by lookupType. Defaults: page=1, size=20. Optional fields=... and search=...")
	public ResponseEntity<LookupValuesResponse> getByLookupType(
			@Parameter(description = "Lookup type (required), e.g. YES_NO", required = true)
			@RequestParam String lookupType,
			@Parameter(description = "Comma-separated fields to include, e.g. lookupCode,meaning")
			@RequestParam(required = false) String fields,
			@Parameter(description = "Page number (1-based). Default 1")
			@RequestParam(defaultValue = "1") int page,
			@Parameter(description = "Page size. Default 20")
			@RequestParam(defaultValue = "20") int size,
			@Parameter(description = "Optional. Case-insensitive match on lookupCode OR meaning. Does not change page/size.")
			@RequestParam(required = false) String search) {
		return ResponseEntity.ok(coreLookupValueService.getByLookupType(lookupType, fields, page, size, search));
	}
}
