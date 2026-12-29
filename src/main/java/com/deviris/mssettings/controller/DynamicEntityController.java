package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.DynamicEntityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({
		"/api/internal/v1/entities",
		"/api/external/v1/entities"
})
@Tag(name = "Dynamic Entities", description = "Config-driven GET/POST/PUT/DELETE for ui_config entities")
public class DynamicEntityController {

	private final DynamicEntityService dynamicEntityService;

	public DynamicEntityController(DynamicEntityService dynamicEntityService) {
		this.dynamicEntityService = dynamicEntityService;
	}

	@GetMapping("/{entityKey}")
	@Operation(summary = "List records for a configured entity. entityKey is configEntityId or entity name. "
			+ "Optional fields=username,email keeps only those javaName keys. "
			+ "Optional filterField and filterValue keep rows whose configured field matches the parent or line id. "
			+ "Optional search keeps rows where any configured text field contains the text (case-insensitive).")
	public ResponseEntity<List<Map<String, Object>>> list(
			@PathVariable String entityKey,
			@Parameter(description = "Comma-separated javaName fields to include, e.g. username,email,fullname")
			@RequestParam(required = false) String fields,
			@Parameter(description = "Configured javaName or dbName to filter by, e.g. orderId or lineId")
			@RequestParam(required = false) String filterField,
			@Parameter(description = "Value that filterField must equal")
			@RequestParam(required = false) String filterValue,
			@Parameter(description = "Optional. Case-insensitive text match on the configured text fields, e.g. A10")
			@RequestParam(required = false) String search) {
		return ResponseEntity.ok(dynamicEntityService.list(entityKey, fields, filterField, filterValue, search));
	}

	@GetMapping("/{entityKey}/{id}")
	@Operation(summary = "Get one record for a configured entity. Optional fields= keeps only those javaName keys.")
	public ResponseEntity<Map<String, Object>> getById(
			@PathVariable String entityKey,
			@PathVariable String id,
			@Parameter(description = "Comma-separated javaName fields to include, e.g. username,email,fullname")
			@RequestParam(required = false) String fields) {
		return ResponseEntity.ok(dynamicEntityService.getById(entityKey, id, fields));
	}

	@PostMapping("/{entityKey}")
	@Operation(summary = "Create a record using visible enabled fields from Redis ui-config.")
	public ResponseEntity<Map<String, Object>> create(
			@PathVariable String entityKey,
			@RequestBody Map<String, Object> body) {
		return ResponseEntity.status(HttpStatus.CREATED).body(dynamicEntityService.create(entityKey, body));
	}

	@PutMapping("/{entityKey}/{id}")
	@Operation(summary = "Update a record using visible enabled fields from Redis ui-config.")
	public ResponseEntity<Map<String, Object>> update(
			@PathVariable String entityKey,
			@PathVariable String id,
			@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(dynamicEntityService.update(entityKey, id, body));
	}

	@DeleteMapping("/{entityKey}/{id}")
	@Operation(summary = "Delete a record. Allowed only when the entity attributeJson has \"allowDelete\": true.")
	public ResponseEntity<Void> delete(@PathVariable String entityKey, @PathVariable String id) {
		dynamicEntityService.delete(entityKey, id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{entityKey}/bulk")
	@Operation(summary = "Save many records in one transaction: {\"create\":[{...}], \"update\":[{\"id\":1,...}], "
			+ "\"delete\":[ids]}. All rows are saved or none. Delete needs \"allowDelete\": true on the entity.")
	public ResponseEntity<Map<String, Object>> bulk(
			@PathVariable String entityKey,
			@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(dynamicEntityService.bulk(entityKey, body));
	}
}
