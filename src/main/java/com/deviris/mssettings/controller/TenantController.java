package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.TenantPreference;
import com.deviris.mssettings.service.ResponseFieldFilter;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.TenantPreferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({
		"/api/internal/v1/tenants",
		"/api/external/v1/tenants"
})
@Tag(name = "Tenants", description = "Tenant preference for the signed-in user")
public class TenantController {

	private final RoleAccessService roleAccessService;
	private final TenantPreferenceService tenantPreferenceService;
	private final ResponseFieldFilter responseFieldFilter;

	public TenantController(
			RoleAccessService roleAccessService,
			TenantPreferenceService tenantPreferenceService,
			ResponseFieldFilter responseFieldFilter) {
		this.roleAccessService = roleAccessService;
		this.tenantPreferenceService = tenantPreferenceService;
		this.responseFieldFilter = responseFieldFilter;
	}

	@GetMapping("/current")
	@Operation(summary = "Get tenant_preferences for the signed-in user's tenant. Optional fields= keeps only those keys.")
	public ResponseEntity<?> current(
			@Parameter(description = "Comma-separated fields to include, e.g. tenantId,tenantName,appUrl")
			@RequestParam(required = false) String fields) {
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		TenantPreference preference = tenantPreferenceService.getByTenantId(tenantId);
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(preference);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(preference, fields));
	}
}
