package com.deviris.mssettings.service;

import com.deviris.mssettings.dto.RoleAccessResponse;

import java.util.Set;

public interface RoleAccessService {

	RoleAccessResponse getAccessForUser(Long userId);

	RoleAccessResponse getAccessForCurrentUser();

	Set<String> permissionNamesForCurrentUser();

	Long resolveTenantIdForCurrentUser();

	boolean currentUserHasPermission(String perName);

	boolean currentUserPermissionIsReadOnly(String perName);
}
