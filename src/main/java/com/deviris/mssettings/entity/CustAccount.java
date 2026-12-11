package com.deviris.mssettings.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "cust_accounts", schema = "qbill")
public class CustAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "cust_account_id_seq")
    @SequenceGenerator(name = "cust_account_id_seq", sequenceName = "cust_accounts_cust_account_id_seq", schema = "qbill", allocationSize = 1)
    @Column(name = "cust_account_id")
    private Long custAccountId;

    @Column(name = "account_number", length = 30, nullable = false)
    private String accountNumber;

    @Column(name = "account_name", length = 240)
    private String accountName;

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

    @Column(name = "customer_type", length = 30)
    private String customerType;

    @Column(name = "primary_salesrep_id")
    private Long primarySalesrepId;

    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "payment_term_id", length = 30)
    private String paymentTermId;

    @Column(name = "application_id")
    private Integer applicationId;

    @Column(name = "status", length = 1)
    private String status;

    @Column(name = "orig_system_reference", length = 240)
    private String origSystemReference;

    @Column(name = "tenant_id")
    private Integer tenantId;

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

    @Column(name = "customer_class", length = 150)
    private String customerClass;

    @Column(name = "start_date_active")
    private LocalDate startDateActive;

    @Column(name = "end_date_active")
    private LocalDate endDateActive;

    @Column(name = "rule_name", length = 255)
    private String ruleName;
}
