package com.deviris.mssettings.controller;

import com.deviris.mssettings.dto.RoleAccessResponse;
import com.deviris.mssettings.dto.UserProfileResponse;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.UserProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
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

	public UserController(UserProfileService userProfileService, RoleAccessService roleAccessService) {
		this.userProfileService = userProfileService;
		this.roleAccessService = roleAccessService;
	}

	@GetMapping("/{userId}")
	@Operation(summary = "Get user by id. Only the signed-in user may read their own record.")
	public ResponseEntity<UserProfileResponse> getById(@PathVariable Long userId) {
		return ResponseEntity.ok(userProfileService.getByUserId(userId));
	}

	@GetMapping("/{userId}/role-permissions")
	@Operation(summary = "Get the user's single role and all permissions assigned to that role")
	public ResponseEntity<RoleAccessResponse> getRolePermissions(@PathVariable Long userId) {
		return ResponseEntity.ok(roleAccessService.getAccessForUser(userId));
	}
}
