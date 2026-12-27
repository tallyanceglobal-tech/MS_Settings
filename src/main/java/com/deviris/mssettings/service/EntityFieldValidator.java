package com.deviris.mssettings.service;

import com.deviris.mssettings.exception.InvalidRequestException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;

/**
 * Config-driven write validation for dynamic entity fields.
 */
public final class EntityFieldValidator {

	private EntityFieldValidator() {
	}

	public static void validate(
			Map<String, Object> field,
			Object raw,
			boolean create,
			boolean present,
			String label,
			Integer schemaMaxLength) {
		if (!EntityFieldRules.isTreatable(field)) {
			return;
		}

		boolean blank = isBlank(raw);
		boolean password = EntityFieldRules.isPassword(field);
		boolean required = EntityFieldRules.isRequired(field);

		if (required) {
			if (create && (!present || blank)) {
				throw new InvalidRequestException(label + " is required.");
			}
			if (!create && present && blank && !password) {
				throw new InvalidRequestException(label + " is required.");
			}
		}

		if (!present || blank) {
			return;
		}

		if (raw instanceof Map || raw instanceof Iterable) {
			throw new InvalidRequestException(label + " has an invalid value.");
		}

		String dataType = valueKind(field);
		switch (dataType) {
			case "boolean" -> validateBoolean(label, raw);
			case "number" -> validateNumber(field, label, raw, schemaMaxLength);
			case "date" -> validateDate(label, raw);
			default -> validateString(field, label, raw, schemaMaxLength);
		}
	}

	public static boolean isBlank(Object value) {
		if (value == null) {
			return true;
		}
		if (value instanceof String text) {
			return text.trim().isEmpty();
		}
		return false;
	}

	private static void validateBoolean(String label, Object raw) {
		if (raw instanceof Boolean) {
			return;
		}
		String text = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
		switch (text) {
			case "true", "y", "yes", "1", "t", "false", "n", "no", "0", "f" -> {
			}
			default -> throw new InvalidRequestException(label + " must be Yes or No.");
		}
	}

	private static void validateNumber(Map<String, Object> field, String label, Object raw, Integer schemaMaxLength) {
		String text = String.valueOf(raw).trim();
		try {
			if (!(raw instanceof Number)) {
				if (text.contains(".")) {
					new BigDecimal(text);
				} else {
					Long.parseLong(text);
				}
			}
		} catch (NumberFormatException ex) {
			throw new InvalidRequestException(label + " must be a number.");
		}

		EntityFieldRules.SizeLimit size = sizeLimit(field, schemaMaxLength);
		String digits = text.replace("-", "").replace(".", "");
		if (size.max() != null && digits.length() > size.max()) {
			throw new InvalidRequestException(label + " cannot be longer than " + size.max() + " digits.");
		}
		if (size.min() != null && digits.length() < size.min()) {
			throw new InvalidRequestException(label + " must be at least " + size.min() + " digits.");
		}
	}

	private static void validateDate(String label, Object raw) {
		String text = String.valueOf(raw).trim();
		try {
			if (text.length() <= 10) {
				LocalDate.parse(text);
				return;
			}
			String normalized = text.replace(" ", "T");
			try {
				LocalDateTime.parse(normalized);
				return;
			} catch (DateTimeParseException ignored) {
				// try offset and instant forms returned by the read API
			}
			try {
				OffsetDateTime.parse(normalized);
			} catch (DateTimeParseException ignored) {
				Instant.parse(normalized);
			}
		} catch (DateTimeParseException | IllegalArgumentException ex) {
			throw new InvalidRequestException(label + " must be a valid date.");
		}
	}

	private static void validateString(
			Map<String, Object> field,
			String label,
			Object raw,
			Integer schemaMaxLength) {
		String text = String.valueOf(raw).trim();
		EntityFieldRules.SizeLimit size = sizeLimit(field, schemaMaxLength);
		if (size.max() != null && text.length() > size.max()) {
			throw new InvalidRequestException(label + " cannot be longer than " + size.max() + " characters.");
		}
		if (size.min() != null && text.length() < size.min()) {
			throw new InvalidRequestException(label + " must be at least " + size.min() + " characters.");
		}
		if (EntityFieldRules.isEmail(field) && !EntityFieldRules.isValidEmail(text)) {
			throw new InvalidRequestException(label + " must be a valid email address.");
		}
		if (EntityFieldRules.isPhone(field) && !EntityFieldRules.isValidPhone(text)) {
			throw new InvalidRequestException(label + " must contain digits only.");
		}
	}

	private static EntityFieldRules.SizeLimit sizeLimit(Map<String, Object> field, Integer schemaMaxLength) {
		EntityFieldRules.SizeLimit configured = EntityFieldRules.parseFieldSize(field.get("fieldSize"));
		Integer max = configured.max() != null ? configured.max() : schemaMaxLength;
		return new EntityFieldRules.SizeLimit(configured.min(), max);
	}

	private static String valueKind(Map<String, Object> field) {
		String fieldType = EntityFieldRules.asString(field.get("fieldType"));
		if (fieldType != null) {
			String type = fieldType.toUpperCase(Locale.ROOT);
			if ("CHECKBOX".equals(type) || "BOOLEAN".equals(type)) {
				return "boolean";
			}
			if ("DATE".equals(type)) {
				return "date";
			}
			if ("NUMERIC_TEXT_BOX".equals(type) || "NUMBER".equals(type)) {
				return "number";
			}
		}
		String configured = EntityFieldRules.asString(field.get("dataType"));
		if (configured != null) {
			String type = configured.toLowerCase(Locale.ROOT);
			if (type.contains("bool")) {
				return "boolean";
			}
			if (type.contains("date") || type.contains("time")) {
				return "date";
			}
			if (type.contains("num") || type.contains("int") || type.contains("decimal") || type.contains("long")) {
				return "number";
			}
		}
		return "string";
	}
}
