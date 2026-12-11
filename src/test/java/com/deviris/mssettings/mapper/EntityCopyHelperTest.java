package com.deviris.mssettings.mapper;

import com.deviris.mssettings.entity.BusinessUnit;
import com.deviris.mssettings.entity.CustAccount;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EntityCopyHelperTest {

	@Test
	void copyNonNull_updatesOnlyProvidedFields_forBusinessUnit() {
		BusinessUnit existing = new BusinessUnit();
		existing.setOrgId(1L);
		existing.setName("Old");
		existing.setStatus("A");
		existing.setBuCode("BU1");

		BusinessUnit patch = new BusinessUnit();
		patch.setName("New");

		EntityCopyHelper.copyNonNull(patch, existing, "orgId", "id");

		assertThat(existing.getName()).isEqualTo("New");
		assertThat(existing.getStatus()).isEqualTo("A");
		assertThat(existing.getBuCode()).isEqualTo("BU1");
		assertThat(existing.getOrgId()).isEqualTo(1L);
	}

	@Test
	void copyNonNull_ignoresNulls_forCustomer() {
		CustAccount existing = new CustAccount();
		existing.setCustAccountId(9L);
		existing.setAccountNumber("C-9");
		existing.setAccountName("Old");
		existing.setCustomerClass("GOLD");

		CustAccount patch = new CustAccount();
		patch.setAccountName("New");
		patch.setCustomerClass(null);

		EntityCopyHelper.copyNonNull(patch, existing, "custAccountId");

		assertThat(existing.getAccountName()).isEqualTo("New");
		assertThat(existing.getCustomerClass()).isEqualTo("GOLD");
		assertThat(existing.getAccountNumber()).isEqualTo("C-9");
	}
}
