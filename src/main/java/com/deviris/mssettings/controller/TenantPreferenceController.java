package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.TenantPreference;
import com.deviris.mssettings.exception.ForbiddenException;
import com.deviris.mssettings.service.ResponseFieldFilter;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.TenantPreferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({
		"/api/internal/v1/tenant-preferences",
		"/api/external/v1/tenant-preferences"
})
@Tag(name = "Tenant Preferences", description = "GET public.tenant_preferences")
public class TenantPreferenceController {

	@Autowired
	private TenantPreferenceService tenantPreferenceService;

	@Autowired
	private RoleAccessService roleAccessService;

	@Autowired
	private ResponseFieldFilter responseFieldFilter;

	@GetMapping
	@Operation(summary = "Get tenant preference for the signed-in user. Optional tenantId must match that tenant. Optional fields= keeps only those keys.")
	public ResponseEntity<?> get(
			@Parameter(description = "Optional tenant id. Must match the signed-in user's tenant.")
			@RequestParam(required = false) Long tenantId,
			@Parameter(description = "Comma-separated fields to include, e.g. tenantId,tenantName,appUrl")
			@RequestParam(required = false) String fields) {
		Long currentTenantId = roleAccessService.resolveTenantIdForCurrentUser();
		if (tenantId != null && !tenantId.equals(currentTenantId)) {
			throw new ForbiddenException("You can only access the signed-in user's tenant.");
		}
		return tenantResponse(tenantPreferenceService.getByTenantId(currentTenantId), fields);
	}

	@GetMapping("/current")
	@Operation(summary = "Get tenant preference for the signed-in user's tenant. Optional fields= keeps only those keys.")
	public ResponseEntity<?> current(
			@Parameter(description = "Comma-separated fields to include, e.g. tenantId,tenantName,appUrl")
			@RequestParam(required = false) String fields) {
		return tenantResponse(
				tenantPreferenceService.getByTenantId(roleAccessService.resolveTenantIdForCurrentUser()),
				fields);
	}

	@GetMapping("/{tenantId}")
	@Operation(summary = "Get tenant preference by tenantId when it matches the signed-in user's tenant. Optional fields= keeps only those keys.")
	public ResponseEntity<?> getById(
			@PathVariable Long tenantId,
			@Parameter(description = "Comma-separated fields to include, e.g. tenantId,tenantName,appUrl")
			@RequestParam(required = false) String fields) {
		Long currentTenantId = roleAccessService.resolveTenantIdForCurrentUser();
		if (!tenantId.equals(currentTenantId)) {
			throw new ForbiddenException("You can only access the signed-in user's tenant.");
		}
		return tenantResponse(tenantPreferenceService.getByTenantId(tenantId), fields);
	}

	private ResponseEntity<?> tenantResponse(TenantPreference preference, String fields) {
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(preference);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(preference, fields));
	}
}
