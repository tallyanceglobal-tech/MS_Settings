package com.deviris.mssettings.controller;

import com.deviris.mssettings.dto.LookupTypeResponse;
import com.deviris.mssettings.dto.LookupTypeWriteRequest;
import com.deviris.mssettings.dto.LookupTypesResponse;
import com.deviris.mssettings.dto.LookupValuesResponse;
import com.deviris.mssettings.service.CoreLookupValueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({
		"/api/internal/v1/lookup-types",
		"/api/external/v1/lookup-types"
})
@Tag(name = "Lookup Types", description = "Core lookup types with value counts. Independent of ui-config.")
public class LookupTypeController {

	@Autowired
	private CoreLookupValueService coreLookupValueService;

	@GetMapping
	@Operation(summary = "List lookup types with value counts. Optional search matches type, name, or purpose.")
	public ResponseEntity<LookupTypesResponse> listTypes(
			@Parameter(description = "Optional. Case-insensitive match on lookup type, name, or purpose.")
			@RequestParam(required = false) String search,
			@Parameter(description = "Page number (1-based). Default 1")
			@RequestParam(defaultValue = "1") int page,
			@Parameter(description = "Page size. Default 500 so the Manage Lookups page can load types in one call.")
			@RequestParam(defaultValue = "500") int size) {
		return ResponseEntity.ok(coreLookupValueService.listTypes(search, page, size));
	}

	@PostMapping
	@Operation(summary = "Create a lookup type. Inserts a header row in core_lookup_values so values can be added next.")
	public ResponseEntity<LookupTypeResponse> createType(@RequestBody LookupTypeWriteRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(coreLookupValueService.createType(request));
	}

	@GetMapping("/{lookupType}")
	@Operation(summary = "Get one lookup type with its value count")
	public ResponseEntity<LookupTypeResponse> getType(@PathVariable String lookupType) {
		return ResponseEntity.ok(coreLookupValueService.getType(lookupType));
	}

	@GetMapping("/{lookupType}/values")
	@Operation(summary = "Get values for any lookup type. Same payload as GET /lookup-values?lookupType=...")
	public ResponseEntity<LookupValuesResponse> getTypeValues(
			@PathVariable String lookupType,
			@RequestParam(required = false) String fields,
			@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size,
			@RequestParam(required = false) String search) {
		return ResponseEntity.ok(coreLookupValueService.getByLookupType(lookupType, fields, page, size, search));
	}
}
