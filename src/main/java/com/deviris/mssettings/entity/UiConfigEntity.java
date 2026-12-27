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
@Table(name = "ui_config_entity")
public class UiConfigEntity {

	@Id
	@Column(name = "config_entity_id")
	private Long configEntityId;

	@Column(name = "config_id", nullable = false)
	private Long configId;

	@Column(name = "name", nullable = false, length = 250)
	private String name;

	@Column(name = "seq_no", nullable = false)
	private Long seqNo;

	@Column(name = "config_type", nullable = false, length = 30)
	private String configType;

	@Column(name = "entity_name", length = 50)
	private String entityName;

	@Column(name = "parent_entity", length = 150)
	private String parentEntity;

	@Column(name = "attribute_json")
	private String attributeJson;

	@Column(name = "tenant_id", nullable = false)
	private Long tenantId;
}
