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
@Table(name = "core_permissions")
public class CorePermission {

	@Id
	@Column(name = "per_id")
	private Long perId;

	@Column(name = "per_name", nullable = false, length = 100)
	private String perName;

	@Column(name = "per_description", nullable = false, length = 100)
	private String perDescription;

	@Column(name = "tenant_id")
	private Integer tenantId;

	@Column(name = "read_only", length = 1)
	private String readOnly;
}
