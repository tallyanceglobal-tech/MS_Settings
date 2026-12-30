package com.deviris.mssettings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * One column of a drawing entry screen: which field a data module shows for a UOM kind,
 * with its label, order, input type and width. Rows with uom_kind ALL apply to every UOM;
 * a row for a specific UOM kind replaces the ALL row of the same section and field.
 */
@Getter
@Setter
@Entity
@Table(name = "drawing_entry_layout")
public class DrawingEntryLayout {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "layout_id")
	private Long layoutId;

	@Column(name = "tenant_id")
	private Long tenantId;

	@Column(name = "data_module", length = 50, nullable = false)
	private String dataModule;

	@Column(name = "uom_kind", length = 20, nullable = false)
	private String uomKind;

	@Column(name = "section", length = 20, nullable = false)
	private String section;

	@Column(name = "field_name", length = 100, nullable = false)
	private String fieldName;

	@Column(name = "label", length = 150, nullable = false)
	private String label;

	@Column(name = "input_type", length = 30)
	private String inputType;

	@Column(name = "seq_no")
	private Integer seqNo;

	@Column(name = "width_px")
	private Integer widthPx;

	@Column(name = "required_flag", length = 1)
	private String requiredFlag;

	@Column(name = "upper_flag", length = 1)
	private String upperFlag;

	@Column(name = "placeholder", length = 150)
	private String placeholder;

	@Column(name = "enabled_flag", length = 1)
	private String enabledFlag;
}
