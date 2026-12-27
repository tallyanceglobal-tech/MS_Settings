package com.deviris.mssettings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "core_role_permissions")
public class CoreRolePermission {

	@Id
	@Column(name = "rp_id")
	private Long rpId;

	@Column(name = "per_id", nullable = false)
	private Long perId;

	@Column(name = "role_id", nullable = false)
	private Long roleId;

	@Column(name = "tenant_id")
	private Long tenantId;
}
