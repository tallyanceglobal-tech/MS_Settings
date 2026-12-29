package com.deviris.mssettings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "cust_accounts")
public class CustAccount {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "cust_account_id_seq")
	@SequenceGenerator(name = "cust_account_id_seq", sequenceName = "cust_accounts_cust_account_id_seq", allocationSize = 1)
	@Column(name = "cust_account_id")
	private Long custAccountId;

	@Column(name = "account_number", length = 30, nullable = false)
	private String accountNumber;

	@Column(name = "account_name", length = 240)
	private String accountName;

	@Column(name = "start_date_active")
	private LocalDate startDateActive;

	@Column(name = "end_date_active")
	private LocalDate endDateActive;

	@Column(name = "last_update_date", nullable = false)
	private LocalDate lastUpdateDate;

	@Column(name = "last_updated_by", nullable = false)
	private Long lastUpdatedBy;

	@Column(name = "creation_date", nullable = false)
	private LocalDate creationDate;

	@Column(name = "created_by", nullable = false)
	private Long createdBy;

	@Column(name = "tenant_id")
	private Integer tenantId;

	@Column(name = "attribute_category", length = 30)
	private String attributeCategory;

	private String attribute1;
	private String attribute2;
	private String attribute3;
	private String attribute4;
	private String attribute5;
	private String attribute6;
	private String attribute7;
	private String attribute8;
	private String attribute9;
	private String attribute10;
	private String attribute11;
	private String attribute12;
	private String attribute13;
	private String attribute14;
	private String attribute15;
	private String attribute16;
	private String attribute17;
	private String attribute18;
	private String attribute19;
	private String attribute20;

	@Column(name = "customer_type", length = 30)
	private String customerType;

	@Column(name = "primary_salesrep_id")
	private Long primarySalesrepId;

	@Column(name = "payment_term_id", length = 30)
	private String paymentTermId;

	@Column(name = "application_id")
	private Integer applicationId;

	@Column(name = "status", length = 1)
	private String status;

	@Column(name = "orig_system_reference", length = 240)
	private String origSystemReference;

	@Column(name = "source", length = 50)
	private String source;

	@Column(name = "orig_system_reference_value", length = 250)
	private String origSystemReferenceValue;

	@Column(name = "partner_id")
	private Long partnerId;

	@Column(name = "primary_flag", length = 1)
	private String primaryFlag;

	@Column(name = "billing_appl_id", length = 240)
	private String billingApplId;

	@Column(name = "customer_class", length = 150)
	private String customerClass;
}
