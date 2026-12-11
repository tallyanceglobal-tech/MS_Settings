package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.UiConfigCacheService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping({
		"/api/internal/v1/ui-config",
		"/api/external/v1/ui-config"
})
@Tag(name = "UI Config", description = "Cached UI config (tabs → fields) from Redis")
public class UiConfigController {

	@Autowired
	private UiConfigCacheService uiConfigCacheService;

	@GetMapping
	@Operation(summary = "Get UI config from Redis. Optional query params: entityId, entityName. "
			+ "No params = all entities; with params = matching entity.")
	public ResponseEntity<Object> getUiConfig(
			@Parameter(description = "configEntityId (e.g. 394)")
			@RequestParam(required = false) Long entityId,
			@Parameter(description = "entityName (e.g. SERVICE_HEADER_ALL)")
			@RequestParam(required = false) String entityName) {
		return ResponseEntity.ok(uiConfigCacheService.getUiConfig(entityId, entityName));
	}

	@PostMapping("/reload")
	@Operation(summary = "Load packaged ui-config JSON into Redis key ui-config:all (local and server).")
	public ResponseEntity<Map<String, Object>> reload(
			@Parameter(description = "Overwrite existing Redis value. Default true.")
			@RequestParam(defaultValue = "true") boolean overwrite) {
		boolean written = uiConfigCacheService.loadFromClasspath(overwrite);
		return ResponseEntity.ok(Map.of(
				"key", "ui-config:all",
				"written", written,
				"overwrite", overwrite));
	}
}

