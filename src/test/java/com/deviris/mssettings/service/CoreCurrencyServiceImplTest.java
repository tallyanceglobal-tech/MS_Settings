package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.CoreCurrency;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.CoreCurrencyRepository;
import com.deviris.mssettings.service.impl.CoreCurrencyServiceImpl;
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
class CoreCurrencyServiceImplTest {

	@Mock
	private CoreCurrencyRepository repository;

	@InjectMocks
	private CoreCurrencyServiceImpl service;

	@Test
	void list_filtersBySearch() {
		CoreCurrency usd = currency("usd", "us dollar", "Y");
		CoreCurrency inr = currency("inr", "indian rupee", "Y");
		when(repository.findAllByOrderByCurrencyCodeAsc()).thenReturn(List.of(inr, usd));

		assertThat(service.list("dollar", null, null)).containsExactly(usd);
	}

	@Test
	void getByCurrencyCode_notFound() {
		when(repository.findByCurrencyCodeIgnoreCase("zzz")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getByCurrencyCode("zzz"))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("zzz");
	}

	private static CoreCurrency currency(String code, String name, String enabled) {
		CoreCurrency row = new CoreCurrency();
		row.setCurrencyCode(code);
		row.setCurrencyName(name);
		row.setEnabledFlag(enabled);
		return row;
	}
}
