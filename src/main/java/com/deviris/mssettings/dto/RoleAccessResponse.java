package com.deviris.mssettings.dto;

import java.util.ArrayList;
import java.util.List;

public class RoleAccessResponse {

	private Long userId;
	private Long roleId;
	private String roleName;
	private String attribute1;
	private Long tenantId;
	private List<PermissionResponse> permissions = new ArrayList<>();

	public Long getUserId() {
		return userId;
	}

	public void setUserId(Long userId) {
		this.userId = userId;
	}

	public Long getRoleId() {
		return roleId;
	}

	public void setRoleId(Long roleId) {
		this.roleId = roleId;
	}

	public String getRoleName() {
		return roleName;
	}

	public void setRoleName(String roleName) {
		this.roleName = roleName;
	}

	public String getAttribute1() {
		return attribute1;
	}

	public void setAttribute1(String attribute1) {
		this.attribute1 = attribute1;
	}

	public Long getTenantId() {
		return tenantId;
	}

	public void setTenantId(Long tenantId) {
		this.tenantId = tenantId;
	}

	public List<PermissionResponse> getPermissions() {
		return permissions;
	}

	public void setPermissions(List<PermissionResponse> permissions) {
		this.permissions = permissions;
	}
}
