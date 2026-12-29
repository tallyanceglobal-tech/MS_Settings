package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.CoreCurrency;

import java.util.List;

public interface CoreCurrencyService {

	List<CoreCurrency> list(String search, String currencyCode, String enabledFlag);

	CoreCurrency getByCurrencyCode(String currencyCode);
}
