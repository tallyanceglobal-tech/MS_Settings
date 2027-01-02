package com.deviris.mssettings.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

import static com.deviris.mssettings.service.impl.ReportSupport.text;

final class AmountWords {

	private static final String[] ONES = { "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
			"Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen",
			"Nineteen" };
	private static final String[] TENS = { "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty",
			"Ninety" };

	private AmountWords() {
	}

	static String of(BigDecimal amount, Map<String, Object> words) {
		String currency = word(words, "currency", "Rupees");
		String fraction = word(words, "fraction", "Paise");
		String only = word(words, "only", "Only");
		String and = word(words, "and", "and");
		String zero = word(words, "zero", "Zero");
		BigDecimal value = amount == null ? BigDecimal.ZERO : amount.abs().setScale(2, RoundingMode.HALF_UP);
		long whole = value.longValue();
		int cents = value.subtract(BigDecimal.valueOf(whole)).movePointRight(2).intValue();
		String text = whole == 0 ? zero : convert(whole).trim();
		StringBuilder out = new StringBuilder(text).append(' ').append(currency);
		if (cents > 0) {
			out.append(' ').append(and).append(' ').append(convert(cents).trim()).append(' ').append(fraction);
		}
		return out.append(' ').append(only).toString().replaceAll("\\s+", " ").trim();
	}

	private static String word(Map<String, Object> words, String key, String fallback) {
		String value = words == null ? "" : text(words.get(key));
		return value.isBlank() ? fallback : value;
	}

	private static String convert(long n) {
		if (n >= 10_000_000L) {
			return convert(n / 10_000_000L) + " Crore " + convert(n % 10_000_000L);
		}
		if (n >= 100_000L) {
			return convert(n / 100_000L) + " Lakh " + convert(n % 100_000L);
		}
		if (n >= 1000L) {
			return hundreds((int) (n / 1000L)) + " Thousand " + hundreds((int) (n % 1000L));
		}
		return hundreds((int) n);
	}

	private static String hundreds(int n) {
		StringBuilder out = new StringBuilder();
		if (n > 99) {
			out.append(ONES[n / 100]).append(" Hundred ");
			n %= 100;
		}
		if (n > 19) {
			out.append(TENS[n / 10]).append(' ');
			n %= 10;
		}
		if (n > 0) {
			out.append(ONES[n]).append(' ');
		}
		return out.toString();
	}
}
