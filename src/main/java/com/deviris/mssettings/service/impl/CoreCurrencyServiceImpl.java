package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.CoreCurrency;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.CoreCurrencyRepository;
import com.deviris.mssettings.service.CoreCurrencyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class CoreCurrencyServiceImpl implements CoreCurrencyService {

	@Autowired
	private CoreCurrencyRepository repository;

	@Override
	@Transactional(readOnly = true)
	public List<CoreCurrency> list(String search, String currencyCode, String enabledFlag) {
		return repository.findAllByOrderByCurrencyCodeAsc().stream()
				.filter(row -> !StringUtils.hasText(currencyCode)
						|| currencyCode.trim().equalsIgnoreCase(nullToEmpty(row.getCurrencyCode())))
				.filter(row -> matchesEnabled(row, enabledFlag))
				.filter(row -> matchesSearch(search, row.getCurrencyCode(), row.getCurrencyName(), row.getSymbol()))
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public CoreCurrency getByCurrencyCode(String currencyCode) {
		return repository.findByCurrencyCodeIgnoreCase(currencyCode)
				.orElseThrow(() -> new ResourceNotFoundException("Currency not found for code=" + currencyCode));
	}

	private static boolean matchesEnabled(CoreCurrency row, String enabledFlag) {
		if (!StringUtils.hasText(enabledFlag) || "ALL".equalsIgnoreCase(enabledFlag.trim())) {
			return true;
		}
		return enabledFlag.trim().equalsIgnoreCase(nullToEmpty(row.getEnabledFlag()));
	}

	private static boolean matchesSearch(String search, String... values) {
		if (!StringUtils.hasText(search)) {
			return true;
		}
		String needle = search.trim().toLowerCase(Locale.ROOT);
		for (String value : values) {
			if (value != null && value.toLowerCase(Locale.ROOT).contains(needle)) {
				return true;
			}
		}
		return false;
	}

	private static String nullToEmpty(String value) {
		return value == null ? "" : value;
	}
}
