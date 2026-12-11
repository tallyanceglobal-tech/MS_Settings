package com.deviris.mssettings.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "cust_acct_sites_all", schema = "qbill")
public class CustAcctSite {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "cust_acct_site_id_seq")
    @SequenceGenerator(name = "cust_acct_site_id_seq", sequenceName = "cust_acct_sites_all_cust_acct_site_id_seq", schema = "qbill", allocationSize = 1)
    @Column(name = "cust_acct_site_id")
    private Long custAcctSiteId;

    @Column(name = "cust_account_id", nullable = false)
    private Long custAccountId;

    @Column(name = "partner_id")
    private Long partnerId;

    @Column(name = "last_update_date", nullable = false)
    private LocalDate lastUpdateDate;

    @Column(name = "last_updated_by", nullable = false)
    private Long lastUpdatedBy;

    @Column(name = "creation_date", nullable = false)
    private LocalDate creationDate;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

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
    private String attribute24;
    private String attribute25;
    private String attribute26;
    private String attribute27;
    private String attribute28;
    private String attribute29;
    private String attribute30;

    @Column(name = "org_id")
    private Long orgId;

    @Column(name = "purpose", length = 30)
    private String purpose;

    @Column(name = "primary_flag", length = 1)
    private String primaryFlag;

    @Column(name = "salesrep", length = 150)
    private String salesrep;

    @Column(name = "status", length = 25)
    private String status;

    @Column(name = "tenant_id")
    private Integer tenantId;

    @Column(name = "payment_terms", length = 45)
    private String paymentTerms;

    @Column(name = "orig_system_reference", length = 240)
    private String origSystemReference;

    @Column(name = "source", length = 50)
    private String source;

    @Column(name = "address1", length = 250)
    private String address1;

    @Column(name = "address2", length = 250)
    private String address2;

    @Column(name = "address3", length = 250)
    private String address3;

    @Column(name = "city", length = 250)
    private String city;

    @Column(name = "county", length = 250)
    private String county;

    @Column(name = "state", length = 250)
    private String state;

    @Column(name = "zip_code", length = 30)
    private String zipCode;

    @Column(name = "country", length = 250)
    private String country;

    @Column(name = "salesrep_id")
    private Long salesrepId;

    @Column(name = "orig_system_reference_value", length = 250)
    private String origSystemReferenceValue;

    @Column(name = "billing_appl_id", length = 240)
    private String billingApplId;

    private BigDecimal attributeNumber1;
    private BigDecimal attributeNumber2;
    private BigDecimal attributeNumber3;
    private BigDecimal attributeNumber4;
    private BigDecimal attributeNumber5;
    private BigDecimal attributeNumber6;
    private BigDecimal attributeNumber7;
    private BigDecimal attributeNumber8;
    private BigDecimal attributeNumber9;
    private BigDecimal attributeNumber10;
    private BigDecimal attributeNumber11;
    private BigDecimal attributeNumber12;

    private LocalDate attributeDate1;
    private LocalDate attributeDate2;
    private LocalDate attributeDate3;
    private LocalDate attributeDate4;
    private LocalDate attributeDate5;
    private LocalDate attributeDate6;
    private LocalDate attributeDate7;
    private LocalDate attributeDate8;
    private LocalDate attributeDate9;
    private LocalDate attributeDate10;
    private LocalDate attributeDate11;
    private LocalDate attributeDate12;

    @Column(name = "bu_set_id")
    private Long buSetId;

    @Column(name = "primary_salesrep_id")
    private Long primarySalesrepId;

    @Column(name = "payment_term_id")
    private Long paymentTermId;

    @Column(name = "site_number", length = 250)
    private String siteNumber;

    @Column(name = "employee_id")
    private Long employeeId;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "location_attr1", length = 150)
    private String locationAttr1;

    @Column(name = "location_attr2", length = 150)
    private String locationAttr2;

    @Column(name = "site_name", length = 240)
    private String siteName;

    @Column(name = "country_name", length = 250)
    private String countryName;

    @Column(name = "contact_name", length = 150)
    private String contactName;

    @Column(name = "emial_address", length = 150)
    private String emialAddress;
}
