package com.deviris.mssettings.service.impl;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionFormulasTest {

	private static Map<String, Object> row(Object... pairs) {
		Map<String, Object> row = new HashMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			row.put((String) pairs[i], pairs[i + 1]);
		}
		return row;
	}

	@Test
	void weightRowUsesWidthLengthAndSectionWeight() {
		Map<String, Object> row = row("width", new BigDecimal("1000"), "length", new BigDecimal("750"),
				"session_weight", new BigDecimal("1"), "item_qty", new BigDecimal("2"));
		ProductionFormulas.recompute(row, "WEIGHT");
		assertEquals(new BigDecimal("0.750"), row.get("item_weight"));
		assertEquals(new BigDecimal("1.500"), row.get("total_item_weight"));
	}

	@Test
	void blankWidthCountsAsOneThousand() {
		Map<String, Object> row = row("length", "2000", "session_weight", "11.7", "item_qty", "3");
		ProductionFormulas.recompute(row, "WEIGHT");
		assertEquals(new BigDecimal("23.400"), row.get("item_weight"));
		assertEquals(new BigDecimal("70.200"), row.get("total_item_weight"));
	}

	@Test
	void otherKindsFillTotalLength() {
		Map<String, Object> meter = row("length_mm", "2500", "item_qty_new", "4");
		ProductionFormulas.recompute(meter, "METER");
		assertEquals(new BigDecimal("10.000"), meter.get("total_length_mtr"));

		Map<String, Object> inch = row("length_mm", "1000", "dia_mm", "50", "item_qty_new", "2");
		ProductionFormulas.recompute(inch, "INCH");
		assertEquals(new BigDecimal("4.000"), inch.get("total_length_mtr"));

		Map<String, Object> cum = row("length_mm", "2000", "width_mm", "500", "height_mm", "500", "item_qty_new", "2");
		ProductionFormulas.recompute(cum, "CUM");
		assertEquals(new BigDecimal("1.000"), cum.get("total_length_mtr"));

		Map<String, Object> each = row("item_qty_new", "3", "qty", "5");
		ProductionFormulas.recompute(each, "EACH");
		assertEquals(new BigDecimal("15.000"), each.get("total_length_mtr"));
	}

	@Test
	void markWeightSumsRowMeasure() {
		List<Map<String, Object>> rows = List.of(row("total_item_weight", "1.5"), row("total_item_weight", "2"));
		assertEquals(new BigDecimal("3.500"), ProductionFormulas.markWeight(rows, "WEIGHT"));
		List<Map<String, Object>> meters = List.of(row("total_length_mtr", "4"), row("total_length_mtr", "1.25"));
		assertEquals(new BigDecimal("5.250"), ProductionFormulas.markWeight(meters, "METER"));
	}

	@Test
	void namesAndComparison() {
		assertEquals("attribute1_n", ProductionFormulas.snake("attribute1N"));
		assertEquals("item_qty_new", ProductionFormulas.snake("itemQtyNew"));
		assertEquals("totalLengthMtr", ProductionFormulas.camel("total_length_mtr"));
		assertTrue(ProductionFormulas.same(new BigDecimal("500.000"), "500"));
		assertTrue(ProductionFormulas.same(null, ""));
		assertFalse(ProductionFormulas.same("C1", "C2"));
		assertEquals("11.7", ProductionFormulas.display(new BigDecimal("11.7000")));
	}
}
