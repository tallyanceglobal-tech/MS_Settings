package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.CoreCurrencyService;
import com.deviris.mssettings.service.ResponseFieldFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping({
		"/api/internal/v1/currencies",
		"/api/external/v1/currencies"
})
@Tag(name = "Currencies", description = "Standalone currency APIs from core_currency")
public class CoreCurrencyController {

	@Autowired
	private CoreCurrencyService coreCurrencyService;

	@Autowired
	private ResponseFieldFilter responseFieldFilter;

	@GetMapping
	@Operation(summary = "List currencies. Optional search, currencyCode, enabledFlag, and fields=.")
	public ResponseEntity<?> getAll(
			@Parameter(description = "Comma-separated fields to include, e.g. currencyCode,currencyName")
			@RequestParam(required = false) String fields,
			@Parameter(description = "Case-insensitive match on currency code, name, or symbol")
			@RequestParam(required = false) String search,
			@RequestParam(required = false) String currencyCode,
			@Parameter(description = "Y, N, or ALL. Default returns every currency.")
			@RequestParam(required = false) String enabledFlag) {
		return listResponse(coreCurrencyService.list(search, currencyCode, enabledFlag), fields);
	}

	@GetMapping("/{currencyCode}")
	@Operation(summary = "Get currency by currency code. Optional fields= keeps only those keys.")
	public ResponseEntity<?> getByCode(
			@PathVariable String currencyCode,
			@Parameter(description = "Comma-separated fields to include, e.g. currencyCode,currencyName")
			@RequestParam(required = false) String fields) {
		return itemResponse(coreCurrencyService.getByCurrencyCode(currencyCode), fields);
	}

	private ResponseEntity<?> listResponse(List<?> rows, String fields) {
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(rows);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(rows, fields));
	}

	private ResponseEntity<?> itemResponse(Object row, String fields) {
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(row);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(row, fields));
	}
}
