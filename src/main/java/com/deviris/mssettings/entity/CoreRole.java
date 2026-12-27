package com.deviris.mssettings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "core_roles")
public class CoreRole {

	@Id
	@Column(name = "role_id")
	private Long roleId;

	@Column(name = "employee_id")
	private Long employeeId;

	@Column(name = "date_from")
	private LocalDate dateFrom;

	@Column(name = "date_to")
	private LocalDate dateTo;

	@Column(name = "role_name", length = 700)
	private String roleName;

	@Column(name = "attribute1", length = 700)
	private String attribute1;

	@Column(name = "tenant_id")
	private Long tenantId;

	@Column(name = "read_only", length = 1)
	private String readOnly;

	@Column(name = "creation_date")
	private LocalDateTime creationDate;

	@Column(name = "last_update_date")
	private LocalDateTime lastUpdateDate;
}
