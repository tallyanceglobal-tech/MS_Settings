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
@Table(name = "core_setting_menu")
public class CoreSettingMenu {

	@Id
	@Column(name = "menu_id")
	private Long menuId;

	@Column(name = "ui_name", nullable = false, length = 100)
	private String uiName;

	@Column(name = "seq_no")
	private Long seqNo;

	@Column(name = "menu_type", length = 100)
	private String menuType;

	@Column(name = "ui_icon", length = 100)
	private String uiIcon;

	@Column(name = "group_name", length = 100)
	private String groupName;

	@Column(name = "group_sub_seq_no")
	private Long groupSubSeqNo;

	@Column(name = "per_name", length = 100)
	private String perName;

	@Column(name = "tenant_id")
	private Long tenantId;

	@Column(name = "ui_url", length = 500)
	private String uiUrl;
}
