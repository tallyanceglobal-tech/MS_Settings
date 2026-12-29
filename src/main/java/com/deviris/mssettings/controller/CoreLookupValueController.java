package com.deviris.mssettings.controller;

import com.deviris.mssettings.dto.LookupValueResponse;
import com.deviris.mssettings.dto.LookupValueWriteRequest;
import com.deviris.mssettings.dto.LookupValuesResponse;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.CoreLookupValueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({
		"/api/internal/v1/lookup-values",
		"/api/external/v1/lookup-values"
})
@Tag(name = "Lookup Values", description = "Standalone lookup value APIs. GET is dynamic by lookupType. Independent of ui-config.")
public class CoreLookupValueController {

	@Autowired
	private CoreLookupValueService coreLookupValueService;

	@GetMapping
	@Operation(summary = "Get lookup values for any lookupType. Defaults: page=1, size=20. Optional fields, search, lookup_type.")
	public ResponseEntity<LookupValuesResponse> getByLookupType(
			@Parameter(description = "Lookup type, e.g. YES_NO or ACCOUNTING_ENTRY_STATUS")
			@RequestParam(required = false) String lookupType,
			@Parameter(description = "Alias for lookupType")
			@RequestParam(name = "lookup_type", required = false) String lookupTypeSnake,
			@Parameter(description = "Comma-separated fields to include, e.g. lookupCode,meaning")
			@RequestParam(required = false) String fields,
			@Parameter(description = "Page number (1-based). Default 1")
			@RequestParam(defaultValue = "1") int page,
			@Parameter(description = "Page size. Default 20")
			@RequestParam(defaultValue = "20") int size,
			@Parameter(description = "Optional. Case-insensitive match on lookupCode, meaning, or description.")
			@RequestParam(required = false) String search) {
		return ResponseEntity.ok(coreLookupValueService.getByLookupType(
				resolveLookupType(lookupType, lookupTypeSnake), fields, page, size, search));
	}

	@GetMapping("/{lookupValueId}")
	@Operation(summary = "Get one lookup value by id")
	public ResponseEntity<LookupValueResponse> getById(@PathVariable Long lookupValueId) {
		return ResponseEntity.ok(coreLookupValueService.getValue(lookupValueId));
	}

	@PostMapping
	@Operation(summary = "Create a lookup value for an existing lookup type")
	public ResponseEntity<LookupValueResponse> create(@RequestBody LookupValueWriteRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(coreLookupValueService.createValue(request));
	}

	@PutMapping("/{lookupValueId}")
	@Operation(summary = "Update an existing lookup value")
	public ResponseEntity<LookupValueResponse> update(
			@PathVariable Long lookupValueId,
			@RequestBody LookupValueWriteRequest request) {
		return ResponseEntity.ok(coreLookupValueService.updateValue(lookupValueId, request));
	}

	private static String resolveLookupType(String lookupType, String lookupTypeSnake) {
		if (StringUtils.hasText(lookupType)) {
			return lookupType.trim();
		}
		if (StringUtils.hasText(lookupTypeSnake)) {
			return lookupTypeSnake.trim();
		}
		throw new InvalidRequestException("Query param lookupType is required");
	}
}
