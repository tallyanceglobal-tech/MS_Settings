package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.ResponseFieldFilter;
import com.deviris.mssettings.service.UiConfigCacheService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping({
		"/api/internal/v1/ui-config",
		"/api/external/v1/ui-config"
})
@Tag(name = "UI Config", description = "DB-backed UI config (tabs → fields) cached in Redis")
public class UiConfigController {

	private final UiConfigCacheService uiConfigCacheService;
	private final ResponseFieldFilter responseFieldFilter;

	public UiConfigController(UiConfigCacheService uiConfigCacheService, ResponseFieldFilter responseFieldFilter) {
		this.uiConfigCacheService = uiConfigCacheService;
		this.responseFieldFilter = responseFieldFilter;
	}

	@GetMapping
	@Operation(summary = "Get UI config from Redis. On cache miss, load ui_config tables, store Redis, then return. "
			+ "Optional query params: entityId, entityName. No params = all entities; with params = matching entity. "
			+ "Optional fields= keeps only those top-level keys.")
	public ResponseEntity<Object> getUiConfig(
			@Parameter(description = "configEntityId (e.g. 5)")
			@RequestParam(required = false) Long entityId,
			@Parameter(description = "entityName (e.g. USER_LOGIN)")
			@RequestParam(required = false) String entityName,
			@Parameter(description = "Comma-separated top-level keys to include, e.g. configEntityId,entityName,tabs")
			@RequestParam(required = false) String fields) {
		return ResponseEntity.ok(responseFieldFilter.apply(uiConfigCacheService.getUiConfig(entityId, entityName), fields));
	}

	@PutMapping
	@Operation(summary = "Rebuild UI config JSON from ui_config tables and replace Redis key ui-config:all.")
	public ResponseEntity<Map<String, Object>> refresh() {
		return ResponseEntity.ok(refreshResponse());
	}

	@PostMapping("/reload")
	@Operation(summary = "Rebuild UI config JSON from the database and replace Redis key ui-config:all.")
	public ResponseEntity<Map<String, Object>> reload() {
		return ResponseEntity.ok(refreshResponse());
	}

	private Map<String, Object> refreshResponse() {
		boolean written = uiConfigCacheService.refreshFromDatabase();
		return Map.of(
				"key", "ui-config:all",
				"written", written,
				"source", "database");
	}
}
