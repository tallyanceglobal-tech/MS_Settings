package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.BusinessUnit;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.BusinessUnitRepository;
import com.deviris.mssettings.service.impl.BusinessUnitServiceImpl;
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

	@InjectMocks
	private BusinessUnitServiceImpl service;

	@Test
	void getAll_returnsUnits() {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(1L);
		unit.setName("HQ");
		when(repository.findAll()).thenReturn(List.of(unit));

		List<BusinessUnit> result = service.getAll();

		assertThat(result).hasSize(1);
		assertThat(result.get(0).getName()).isEqualTo("HQ");
	}

	@Test
	void getByOrgId_found() {
		BusinessUnit unit = new BusinessUnit();
		unit.setOrgId(10L);
		when(repository.findById(10L)).thenReturn(Optional.of(unit));

		assertThat(service.getByOrgId(10L).getOrgId()).isEqualTo(10L);
	}

	@Test
	void getByOrgId_notFound() {
		when(repository.findById(99L)).thenReturn(Optional.empty());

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

		when(repository.findById(1L)).thenReturn(Optional.of(existing));
		when(repository.save(any(BusinessUnit.class))).thenAnswer(inv -> inv.getArgument(0));

		BusinessUnit updated = service.update(1L, request);

		assertThat(updated.getName()).isEqualTo("Updated");
		assertThat(updated.getStatus()).isEqualTo("A");
		assertThat(updated.getOrgId()).isEqualTo(1L);
		assertThat(updated.getLastUpdateDate()).isNotNull();
	}
}
