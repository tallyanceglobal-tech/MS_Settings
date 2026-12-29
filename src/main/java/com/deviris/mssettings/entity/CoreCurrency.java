package com.deviris.mssettings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "core_currency")
public class CoreCurrency {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "currency_id")
	private Long currencyId;

	@Column(name = "currency_code", length = 15, nullable = false)
	private String currencyCode;

	@Column(name = "currency_name", length = 100, nullable = false)
	private String currencyName;

	@Column(name = "symbol", length = 10)
	private String symbol;

	@Column(name = "\"precision\"")
	private Integer precision;

	@Column(name = "extended_precision")
	private Integer extendedPrecision;

	@Column(name = "minimum_accountable_unit", precision = 18, scale = 6)
	private BigDecimal minimumAccountableUnit;

	@Column(name = "enabled_flag", length = 1)
	private String enabledFlag;

	@Column(name = "start_date_active")
	private LocalDate startDateActive;

	@Column(name = "end_date_active")
	private LocalDate endDateActive;

	@Column(name = "attribute_category", length = 30)
	private String attributeCategory;

	private String attribute1;
	private String attribute2;
	private String attribute3;
	private String attribute4;
	private String attribute5;

	@Column(name = "creation_date", nullable = false)
	private LocalDate creationDate;

	@Column(name = "created_by", nullable = false)
	private Long createdBy;

	@Column(name = "last_update_date", nullable = false)
	private LocalDate lastUpdateDate;

	@Column(name = "last_updated_by", nullable = false)
	private Long lastUpdatedBy;
}
