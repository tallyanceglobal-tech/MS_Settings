package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.TenantPreference;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.TenantPreferenceRepository;
import com.deviris.mssettings.service.impl.TenantPreferenceServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TenantPreferenceServiceImplTest {

	@Mock
	private TenantPreferenceRepository repository;

	@InjectMocks
	private TenantPreferenceServiceImpl service;

	@Test
	void getAll_returnsRows() {
		TenantPreference row = new TenantPreference();
		row.setTenantId(200L);
		row.setTenantName("Tallyance");
		when(repository.findAll()).thenReturn(List.of(row));

		List<TenantPreference> result = service.getAll();

		assertThat(result).hasSize(1);
		assertThat(result.get(0).getTenantId()).isEqualTo(200L);
	}

	@Test
	void getByTenantId_found() {
		TenantPreference row = new TenantPreference();
		row.setTenantId(200L);
		when(repository.findById(200L)).thenReturn(Optional.of(row));

		assertThat(service.getByTenantId(200L).getTenantId()).isEqualTo(200L);
	}

	@Test
	void getByTenantId_notFound() {
		when(repository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getByTenantId(99L))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("99");
	}

	@Test
	void getByTenantId_nullRejected() {
		assertThatThrownBy(() -> service.getByTenantId(null))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessageContaining("tenantId");
	}
}
