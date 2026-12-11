package com.deviris.mssettings.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "business_units", schema = "qbill")
public class BusinessUnit {

    @Column(name = "id", insertable = false, updatable = false)
    private Long id;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "bu_org_id_seq")
    @SequenceGenerator(name = "bu_org_id_seq", sequenceName = "business_units_org_id_seq", schema = "qbill", allocationSize = 1)
    @Column(name = "org_id")
    private Long orgId;

    @Column(name = "name", length = 960)
    private String name;

    @Column(name = "date_from")
    private LocalDate dateFrom;

    @Column(name = "date_to")
    private LocalDate dateTo;

    @Column(name = "status", length = 120)
    private String status;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "creation_date")
    private LocalDateTime creationDate;

    @Column(name = "last_updated_by")
    private Long lastUpdatedBy;

    @Column(name = "last_update_date")
    private LocalDateTime lastUpdateDate;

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

    @Column(name = "orig_system_reference", length = 150)
    private String origSystemReference;

    @Column(name = "orig_system_reference_value", length = 150)
    private String origSystemReferenceValue;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Column(name = "bill_sch_status", length = 150)
    private String billSchStatus;

    @Column(name = "acct_address_set_id")
    private Long acctAddressSetId;

    @Column(name = "bu_code", length = 150)
    private String buCode;

    @Column(name = "parent_code", length = 150)
    private String parentCode;

    @Column(name = "parent_name", length = 250)
    private String parentName;

    @Column(name = "set_of_books_id")
    private Long setOfBooksId;

    @Column(name = "conversion_type", length = 250)
    private String conversionType;

    @Column(name = "accounting_period_frequency", length = 20)
    private String accountingPeriodFrequency;

    @Column(name = "product_catalog_id")
    private Long productCatalogId;

    @Column(name = "invoice_trx_type", length = 240)
    private String invoiceTrxType;

    @Column(name = "credit_memo_trx_type", length = 240)
    private String creditMemoTrxType;

    @Column(name = "adj_trx_type", length = 240)
    private String adjTrxType;

    @Column(name = "adj_credit_trx_type", length = 240)
    private String adjCreditTrxType;

    @Column(name = "primary_legal_entity_id")
    private Long primaryLegalEntityId;

    @Column(name = "ledger", length = 250)
    private String ledger;

    @Column(name = "price_list_id")
    private Long priceListId;

    @Column(name = "ledger_id")
    private Long ledgerId;

    @Column(name = "ar_disbursement_type", length = 30)
    private String arDisbursementType;

    @Column(name = "enable_amendement", length = 20)
    private String enableAmendement;

    @Column(name = "min_approval_amount")
    private BigDecimal minApprovalAmount;

    @Column(name = "tax_control", length = 25)
    private String taxControl;

    @Column(name = "territory_code", length = 150)
    private String territoryCode;

    @Column(name = "calendar", length = 25)
    private String calendar;
}
