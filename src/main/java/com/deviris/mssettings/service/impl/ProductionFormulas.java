package com.deviris.mssettings.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;

final class ProductionFormulas {

	static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);
	private static final BigDecimal DIA_DIVISOR = BigDecimal.valueOf(25);

	private ProductionFormulas() {
	}

	static BigDecimal num(Object value) {
		if (value == null) {
			return BigDecimal.ZERO;
		}
		if (value instanceof BigDecimal decimal) {
			return decimal;
		}
		if (value instanceof Number number) {
			return new BigDecimal(number.toString());
		}
		String text = String.valueOf(value).trim();
		if (text.isEmpty()) {
			return BigDecimal.ZERO;
		}
		try {
			return new BigDecimal(text);
		} catch (NumberFormatException ex) {
			return BigDecimal.ZERO;
		}
	}

	static BigDecimal round(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(3, RoundingMode.HALF_UP);
	}

	static boolean positive(BigDecimal value) {
		return value != null && value.signum() > 0;
	}

	static void recompute(Map<String, Object> row, String kind) {
		if (ProductionSetup.WEIGHT.equals(kind)) {
			BigDecimal width = num(row.get("width"));
			if (!positive(width)) {
				width = THOUSAND;
			}
			BigDecimal itemWeight = round(width.divide(THOUSAND, 10, RoundingMode.HALF_UP)
					.multiply(num(row.get("length")).divide(THOUSAND, 10, RoundingMode.HALF_UP))
					.multiply(num(row.get("session_weight"))));
			row.put("item_weight", itemWeight);
			row.put("total_item_weight", round(itemWeight.multiply(num(row.get("item_qty")))));
			return;
		}
		BigDecimal qty = num(row.get("item_qty_new"));
		BigDecimal lengthM = num(row.get("length_mm")).divide(THOUSAND, 10, RoundingMode.HALF_UP);
		BigDecimal total = switch (kind) {
			case "METER" -> lengthM.multiply(qty);
			case "INCH" -> lengthM.multiply(num(row.get("dia_mm")).divide(DIA_DIVISOR, 10, RoundingMode.HALF_UP)).multiply(qty);
			case "SQM" -> lengthM.multiply(num(row.get("width_mm")).divide(THOUSAND, 10, RoundingMode.HALF_UP)).multiply(qty);
			case "CUM" -> lengthM.multiply(num(row.get("width_mm")).divide(THOUSAND, 10, RoundingMode.HALF_UP))
					.multiply(num(row.get("height_mm")).divide(THOUSAND, 10, RoundingMode.HALF_UP)).multiply(qty);
			case "EACH" -> qty.multiply(num(row.get("qty")));
			default -> num(row.get("total_length_mtr"));
		};
		row.put("total_length_mtr", round(total));
	}

	static BigDecimal measure(Map<String, Object> row, String kind) {
		return num(ProductionSetup.WEIGHT.equals(kind) ? row.get("total_item_weight") : row.get("total_length_mtr"));
	}

	static BigDecimal markWeight(Collection<Map<String, Object>> rows, String kind) {
		BigDecimal sum = BigDecimal.ZERO;
		for (Map<String, Object> row : rows) {
			sum = sum.add(measure(row, kind));
		}
		return round(sum);
	}

	static String snake(String camel) {
		return camel.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
	}

	static String camel(String snake) {
		StringBuilder out = new StringBuilder();
		boolean upperNext = false;
		for (char ch : snake.toLowerCase(Locale.ROOT).toCharArray()) {
			if (ch == '_') {
				upperNext = true;
				continue;
			}
			out.append(upperNext ? Character.toUpperCase(ch) : ch);
			upperNext = false;
		}
		return out.toString();
	}

	static boolean same(Object left, Object right) {
		boolean leftBlank = left == null || String.valueOf(left).isBlank();
		boolean rightBlank = right == null || String.valueOf(right).isBlank();
		if (leftBlank || rightBlank) {
			return leftBlank && rightBlank;
		}
		if (left instanceof Number || right instanceof Number) {
			try {
				return num(left).compareTo(new BigDecimal(String.valueOf(right).trim())) == 0
						&& num(right).compareTo(new BigDecimal(String.valueOf(left).trim())) == 0;
			} catch (NumberFormatException ex) {
				return false;
			}
		}
		return String.valueOf(left).trim().equals(String.valueOf(right).trim());
	}

	static String display(Object value) {
		if (value == null || String.valueOf(value).isBlank()) {
			return "blank";
		}
		if (value instanceof BigDecimal decimal) {
			return decimal.stripTrailingZeros().toPlainString();
		}
		return String.valueOf(value).trim();
	}
}
