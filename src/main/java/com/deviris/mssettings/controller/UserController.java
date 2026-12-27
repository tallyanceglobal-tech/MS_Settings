package com.deviris.mssettings.controller;

import com.deviris.mssettings.dto.RoleAccessResponse;
import com.deviris.mssettings.dto.UserProfileResponse;
import com.deviris.mssettings.service.ResponseFieldFilter;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.UserProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({
		"/api/internal/v1/users",
		"/api/external/v1/users"
})
@Tag(name = "Users", description = "Logged-in user profile and role permissions")
public class UserController {

	private final UserProfileService userProfileService;
	private final RoleAccessService roleAccessService;
	private final ResponseFieldFilter responseFieldFilter;

	public UserController(
			UserProfileService userProfileService,
			RoleAccessService roleAccessService,
			ResponseFieldFilter responseFieldFilter) {
		this.userProfileService = userProfileService;
		this.roleAccessService = roleAccessService;
		this.responseFieldFilter = responseFieldFilter;
	}

	@GetMapping("/{userId}")
	@Operation(summary = "Get user by id. Only the signed-in user may read their own record. Optional fields= keeps only those keys.")
	public ResponseEntity<?> getById(
			@PathVariable Long userId,
			@Parameter(description = "Comma-separated fields to include, e.g. username,email,fullname")
			@RequestParam(required = false) String fields) {
		UserProfileResponse user = userProfileService.getByUserId(userId);
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(user);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(user, fields));
	}

	@GetMapping("/{userId}/role-permissions")
	@Operation(summary = "Get the user's single role and all permissions assigned to that role. Optional fields= keeps only those top-level keys.")
	public ResponseEntity<?> getRolePermissions(
			@PathVariable Long userId,
			@Parameter(description = "Comma-separated top-level fields to include, e.g. roleName,permissions")
			@RequestParam(required = false) String fields) {
		RoleAccessResponse access = roleAccessService.getAccessForUser(userId);
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(access);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(access, fields));
	}
}
