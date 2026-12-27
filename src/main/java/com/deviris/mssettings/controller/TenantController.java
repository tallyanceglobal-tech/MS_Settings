package com.deviris.mssettings.controller;

import com.deviris.mssettings.entity.TenantPreference;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.TenantPreferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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

	public TenantController(
			RoleAccessService roleAccessService,
			TenantPreferenceService tenantPreferenceService) {
		this.roleAccessService = roleAccessService;
		this.tenantPreferenceService = tenantPreferenceService;
	}

	@GetMapping("/current")
	@Operation(summary = "Get tenant_preferences for the signed-in user's tenant")
	public ResponseEntity<TenantPreference> current() {
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		return ResponseEntity.ok(tenantPreferenceService.getByTenantId(tenantId));
	}
}
