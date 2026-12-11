package com.deviris.mssettings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "core_lookup_values", schema = "qbill")
public class CoreLookupValue {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "lookup_value_id")
	private Long lookupValueId;

	@Column(name = "attribute1", length = 3000)
	private String attribute1;

	@Column(name = "attribute2", length = 150)
	private String attribute2;

	@Column(name = "attribute3", length = 150)
	private String attribute3;

	@Column(name = "attribute4", length = 150)
	private String attribute4;

	@Column(name = "attribute5", length = 150)
	private String attribute5;

	@Column(name = "attribute6", length = 150)
	private String attribute6;

	@Column(name = "attribute7", length = 150)
	private String attribute7;

	@Column(name = "attribute8", length = 150)
	private String attribute8;

	@Column(name = "attribute9", length = 150)
	private String attribute9;

	@Column(name = "attribute10", length = 150)
	private String attribute10;

	@Column(name = "attribute11", length = 150)
	private String attribute11;

	@Column(name = "attribute12", length = 150)
	private String attribute12;

	@Column(name = "attribute13", length = 150)
	private String attribute13;

	@Column(name = "attribute14", length = 150)
	private String attribute14;

	@Column(name = "attribute15", length = 150)
	private String attribute15;

	@Column(name = "attribute_category", length = 30)
	private String attributeCategory;

	@Column(name = "created_by")
	private Long createdBy;

	@Column(name = "creation_date")
	private LocalDateTime creationDate;

	@Column(name = "description", length = 240)
	private String description;

	@Column(name = "editable_flag", length = 1)
	private String editableFlag;

	@Column(name = "enabled_flag", length = 1)
	private String enabledFlag;

	@Column(name = "end_date_active")
	private LocalDateTime endDateActive;

	@Column(name = "language", length = 30)
	private String language;

	@Column(name = "last_update_date")
	private LocalDateTime lastUpdateDate;

	@Column(name = "last_updated_by")
	private Long lastUpdatedBy;

	@Column(name = "leaf_node", length = 1)
	private String leafNode;

	@Column(name = "lookup_code", length = 50)
	private String lookupCode;

	@Column(name = "lookup_type", length = 50)
	private String lookupType;

	@Column(name = "lookup_type_desc", length = 240)
	private String lookupTypeDesc;

	@Column(name = "lookup_type_purpose", length = 240)
	private String lookupTypePurpose;

	@Column(name = "meaning", length = 80)
	private String meaning;

	@Column(name = "org_id")
	private Long orgId;

	@Column(name = "security_group_id")
	private Long securityGroupId;

	@Column(name = "source_lang", length = 4)
	private String sourceLang;

	@Column(name = "start_date_active")
	private LocalDateTime startDateActive;

	@Column(name = "tag", length = 150)
	private String tag;

	@Column(name = "tenant_id")
	private Long tenantId;

	@Column(name = "territory_code", length = 2)
	private String territoryCode;

	@Column(name = "view_application_id")
	private Long viewApplicationId;
}
