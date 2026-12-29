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
@Table(name = "ui_config_details")
public class UiConfigDetail {

	@Id
	@Column(name = "config_details_id")
	private Long configDetailsId;

	@Column(name = "config_entity_id", nullable = false)
	private Long configEntityId;

	@Column(name = "obj_type", length = 50)
	private String objType;

	@Column(name = "java_name", length = 250)
	private String javaName;

	@Column(name = "db_name", length = 250)
	private String dbName;

	@Column(name = "default_prompt", length = 250)
	private String defaultPrompt;

	@Column(name = "prompt", length = 250)
	private String prompt;

	@Column(name = "visible", length = 1)
	private String visible;

	@Column(name = "system_restrict", length = 1)
	private String systemRestrict;

	@Column(name = "seq_no")
	private Integer seqNo;

	@Column(name = "required", length = 1)
	private String required;

	@Column(name = "lov_type", length = 150)
	private String lovType;

	@Column(name = "lov_api", length = 1000)
	private String lovApi;

	@Column(name = "lov_key", length = 150)
	private String lovKey;

	@Column(name = "lov_value", length = 150)
	private String lovValue;

	@Column(name = "dependent_on", length = 3000)
	private String dependentOn;

	@Column(name = "attribute_json")
	private String attributeJson;

	@Column(name = "data_type", length = 50)
	private String dataType;

	@Column(name = "is_mandatory", length = 1)
	private String isMandatory;

	@Column(name = "field_position", length = 150)
	private String fieldPosition;

	@Column(name = "field_seq_no", length = 150)
	private String fieldSeqNo;

	@Column(name = "tab_seq_no", length = 150)
	private String tabSeqNo;

	@Column(name = "entity_name", length = 150)
	private String entityName;

	@Column(name = "tab_name", length = 150)
	private String tabName;

	@Column(name = "field_type", length = 50)
	private String fieldType;

	@Column(name = "field_size", length = 150)
	private String fieldSize;

	@Column(name = "tenant_id")
	private Long tenantId;
}
