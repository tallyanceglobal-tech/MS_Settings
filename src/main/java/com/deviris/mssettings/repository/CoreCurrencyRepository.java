package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.CoreCurrency;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CoreCurrencyRepository extends JpaRepository<CoreCurrency, Long> {

	List<CoreCurrency> findAllByOrderByCurrencyCodeAsc();

	Optional<CoreCurrency> findByCurrencyCodeIgnoreCase(String currencyCode);
}
