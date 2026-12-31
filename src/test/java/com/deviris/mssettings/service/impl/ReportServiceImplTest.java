package com.deviris.mssettings.service.impl;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReportServiceImplTest {

	@Test
	void raNumbersSortByTheirNumber() {
		List<String> ras = new ArrayList<>(List.of("RA.10", "RA.2", "LOT 12", "RA.01", "TEST"));
		ras.sort(ReportServiceImpl::compareRa);
		assertEquals(List.of("RA.01", "RA.2", "RA.10", "LOT 12", "TEST"), ras);
	}
}
