package com.deviris.mssettings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "tenant_preferences")
public class TenantPreference {

	@Id
	@Column(name = "tenant_id", nullable = false)
	private Long tenantId;

	@Column(name = "conversion_type", length = 500)
	private String conversionType;

	@Column(name = "app_url", length = 500)
	private String appUrl;

	@Column(name = "tenant_db_identifier", length = 10)
	private String tenantDbIdentifier;

	@Column(name = "tenant_env_identifier", length = 10)
	private String tenantEnvIdentifier;

	@Column(name = "instance_type", length = 250)
	private String instanceType;

	@Column(name = "tenant_name", length = 50)
	private String tenantName;

	@Column(name = "environment_type", length = 25)
	private String environmentType;

	@Column(name = "logo")
	private byte[] logo;

	@Column(name = "created_by")
	private Long createdBy;

	@Column(name = "creation_date", nullable = false)
	private LocalDateTime creationDate;

	@Column(name = "last_updated_by")
	private Long lastUpdatedBy;

	@Column(name = "last_update_date", nullable = false)
	private LocalDateTime lastUpdateDate;
}
