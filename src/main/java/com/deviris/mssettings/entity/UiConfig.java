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
@Table(name = "ui_config")
public class UiConfig {

	@Id
	@Column(name = "config_id")
	private Long configId;

	@Column(name = "config_name", nullable = false, length = 250)
	private String configName;

	@Column(name = "tenant_id", nullable = false)
	private Long tenantId;

	@Column(name = "prf_parent_id")
	private Long prfParentId;

	@Column(name = "system_restrict", nullable = false, length = 20)
	private String systemRestrict;

	@Column(name = "attribute_json")
	private String attributeJson;
}
