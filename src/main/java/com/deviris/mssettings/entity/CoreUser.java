package com.deviris.mssettings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "core_user")
public class CoreUser {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "user_id")
	private Long userId;

	@Column(name = "phone_number", nullable = false, length = 20)
	private String phoneNumber;

	@Column(name = "email", nullable = false, length = 255)
	private String email;

	@Column(name = "fullname", nullable = false, length = 255)
	private String fullname;

	@Column(name = "password", nullable = false, length = 255)
	private String password;

	@Column(name = "username", nullable = false, length = 255)
	private String username;

	@Column(name = "role", length = 255)
	private String role;

	@Column(name = "register_time")
	private LocalDateTime registerTime;

	@Column(name = "register_date")
	private LocalDate registerDate;

	@Column(name = "verified", nullable = false)
	private boolean verified;

	@Column(name = "tenant_id")
	private Long tenantId;

	@Column(name = "created_by", length = 255)
	private String createdBy;

	@Column(name = "creation_date")
	private LocalDateTime creationDate;

	@Column(name = "last_update_date")
	private LocalDateTime lastUpdateDate;

	@Column(name = "last_updated_by", length = 255)
	private String lastUpdatedBy;

	@Column(name = "role_id")
	private Long roleId;

	@Column(name = "two_factor_enabled", nullable = false)
	private boolean twoFactorEnabled;

	@Column(name = "two_factor_secret", length = 255)
	private String twoFactorSecret;

	@Column(name = "two_factor_verified", nullable = false)
	private boolean twoFactorVerified;
}
