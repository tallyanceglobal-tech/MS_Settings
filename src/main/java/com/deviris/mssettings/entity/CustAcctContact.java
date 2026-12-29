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
@Table(name = "cust_acct_contacts")
public class CustAcctContact {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "cust_acct_contact_id_seq")
	@SequenceGenerator(name = "cust_acct_contact_id_seq", sequenceName = "cust_acct_contacts_contact_id_seq", allocationSize = 1)
	@Column(name = "contact_id")
	private Long contactId;

	@Column(name = "cust_account_id")
	private Long custAccountId;

	@Column(name = "cust_acct_site_id")
	private Long custAcctSiteId;

	@Column(name = "primary_flag", length = 1)
	private String primaryFlag;

	@Column(name = "contact_name", length = 150)
	private String contactName;

	@Column(name = "email_address", length = 150)
	private String emailAddress;

	@Column(name = "role_type", length = 30)
	private String roleType;

	@Column(name = "relationship_id")
	private Long relationshipId;

	@Column(name = "status", length = 1)
	private String status;

	@Column(name = "orig_system_reference", length = 240)
	private String origSystemReference;

	@Column(name = "source", length = 50)
	private String source;

	@Column(name = "orig_system_reference_value", length = 250)
	private String origSystemReferenceValue;

	@Column(name = "billing_appl_id", length = 240)
	private String billingApplId;

	@Column(name = "last_update_date")
	private LocalDate lastUpdateDate;

	@Column(name = "last_updated_by")
	private Long lastUpdatedBy;

	@Column(name = "creation_date")
	private LocalDate creationDate;

	@Column(name = "created_by")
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
	private String attribute21;
	private String attribute22;
	private String attribute23;
}
