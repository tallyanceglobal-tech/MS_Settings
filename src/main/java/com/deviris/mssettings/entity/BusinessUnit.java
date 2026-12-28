package com.deviris.mssettings.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "business_units")
public class BusinessUnit {

    @Column(name = "id", insertable = false, updatable = false)
    private Long id;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "bu_org_id_seq")
    @SequenceGenerator(name = "bu_org_id_seq", sequenceName = "business_units_org_id_seq", allocationSize = 1)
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

    @Column(name = "attribute1", length = 150)
    private String attribute1;
    @Column(name = "attribute2", length = 150)
    private String attribute2;
    @Column(name = "attribute3", length = 150)
    private String attribute3;
    @Column(name = "attribute4", length = 150)
    private String attribute4;
    @Column(name = "attribute5", length = 150)
    private String attribute5;
    @Column(name = "attribute6", length = 150)
    private String attribute6;
    @Column(name = "attribute7", length = 150)
    private String attribute7;
    @Column(name = "attribute8", length = 150)
    private String attribute8;
    @Column(name = "attribute9", length = 150)
    private String attribute9;
    @Column(name = "attribute10", length = 150)
    private String attribute10;
    @Column(name = "attribute11", length = 150)
    private String attribute11;
    @Column(name = "attribute12", length = 150)
    private String attribute12;
    @Column(name = "attribute13", length = 150)
    private String attribute13;
    @Column(name = "attribute14", length = 150)
    private String attribute14;
    @Column(name = "attribute15", length = 150)
    private String attribute15;
    @Column(name = "attribute16", length = 150)
    private String attribute16;
    @Column(name = "attribute17", length = 150)
    private String attribute17;
    @Column(name = "attribute18", length = 150)
    private String attribute18;
    @Column(name = "attribute19", length = 150)
    private String attribute19;
    @Column(name = "attribute20", length = 150)
    private String attribute20;

    @Column(name = "orig_system_reference", length = 150)
    private String origSystemReference;

    @Column(name = "orig_system_reference_value", length = 150)
    private String origSystemReferenceValue;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Column(name = "acct_address_set_id")
    private Long acctAddressSetId;

    @Column(name = "bu_code", length = 150)
    private String buCode;

    @Column(name = "parent_code", length = 150)
    private String parentCode;

    @Column(name = "parent_name", length = 250)
    private String parentName;

    @Column(name = "ledger_id")
    private Long ledgerId;

    @Column(name = "tax_control", length = 25)
    private String taxControl;

    @Column(name = "territory_code", length = 150)
    private String territoryCode;

    @Column(name = "calendar", length = 25)
    private String calendar;
}
