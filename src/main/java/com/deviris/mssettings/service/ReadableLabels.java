package com.deviris.mssettings.service;

import org.springframework.util.StringUtils;

public final class ReadableLabels {

	private ReadableLabels() {
	}

	public static boolean isPlaceholder(String value) {
		if (!StringUtils.hasText(value)) {
			return true;
		}
		String text = value.trim();
		if ("CURRENT_TIMESTAMP".equalsIgnoreCase(text)) {
			return true;
		}
		return text.matches("^\\d{4}-\\d{2}-\\d{2}.*");
	}

	public static String firstReadable(String... values) {
		if (values == null) {
			return null;
		}
		for (String value : values) {
			if (!isPlaceholder(value)) {
				return value.trim();
			}
		}
		return null;
	}
}
