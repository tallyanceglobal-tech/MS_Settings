package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.BusinessUnit;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.BusinessUnitRepository;
import com.deviris.mssettings.service.impl.BusinessUnitServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BusinessUnitServiceImplTest {

	@Mock
	private BusinessUnitRepository repository;

	@Mock
	private RoleAccessService roleAccessService;

	@InjectMocks
	private BusinessUnitServiceImpl service;

	@BeforeEach
	void currentTenant() {
		when(roleAccessService.resolveTenantIdForCurrentUser()).thenReturn(200L);
	}

	@Test
	void list_returnsTenantUnits() {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(1L);
		unit.setName("HQ");
		when(repository.findByTenantIdOrderByOrgIdAsc(200L)).thenReturn(List.of(unit));

		List<BusinessUnit> result = service.list(null);

		assertThat(result).hasSize(1);
		assertThat(result.get(0).getName()).isEqualTo("HQ");
	}

	@Test
	void list_searchesOrgIdOrName() {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(12345L);
		unit.setName("Tallyance");
		when(repository.searchByTenantIdAndOrgIdOrName(200L, "tally")).thenReturn(List.of(unit));

		List<BusinessUnit> result = service.list(" tally ");

		assertThat(result).hasSize(1);
		assertThat(result.get(0).getOrgId()).isEqualTo(12345L);
	}

	@Test
	void getByOrgId_found() {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(10L);
		when(repository.findByOrgIdAndTenantId(10L, 200L)).thenReturn(Optional.of(unit));

		assertThat(service.getByOrgId(10L).getOrgId()).isEqualTo(10L);
	}

	@Test
	void getByOrgId_notFound() {
		when(repository.findByOrgIdAndTenantId(99L, 200L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getByOrgId(99L))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("99");
	}

	@Test
	void create_clearsIdsAndSetsAuditDefaults() {
		BusinessUnit request = new BusinessUnit();
		request.setOrgId(5L);
		request.setId(5L);
		request.setName("New BU");

		when(repository.save(any(BusinessUnit.class))).thenAnswer(inv -> {
			BusinessUnit saved = inv.getArgument(0);
			assertThat(saved.getOrgId()).isNull();
			assertThat(saved.getId()).isNull();
			assertThat(saved.getTenantId()).isEqualTo(200L);
			assertThat(saved.getCreatedBy()).isEqualTo(0L);
			assertThat(saved.getCreationDate()).isNotNull();
			saved.setOrgId(100L);
			return saved;
		});

		BusinessUnit created = service.create(request);

		verify(repository).save(any(BusinessUnit.class));
		assertThat(created.getOrgId()).isEqualTo(100L);
		assertThat(created.getName()).isEqualTo("New BU");
	}

	@Test
	void update_mergesNonNullFields() {
		BusinessUnit existing = new BusinessUnit();
		existing.setOrgId(1L);
		existing.setName("Old");
		existing.setStatus("A");

		BusinessUnit request = new BusinessUnit();
		request.setName("Updated");

		when(repository.findByOrgIdAndTenantId(1L, 200L)).thenReturn(Optional.of(existing));
		when(repository.save(any(BusinessUnit.class))).thenAnswer(inv -> inv.getArgument(0));

		BusinessUnit updated = service.update(1L, request);

		assertThat(updated.getName()).isEqualTo("Updated");
		assertThat(updated.getStatus()).isEqualTo("A");
		assertThat(updated.getOrgId()).isEqualTo(1L);
		assertThat(updated.getLastUpdateDate()).isNotNull();
	}
}
