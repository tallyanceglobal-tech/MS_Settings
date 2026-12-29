package com.deviris.mssettings.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Config-driven rules for which ui_config_details columns the write API may treat.
 */
public final class EntityFieldRules {

	private EntityFieldRules() {
	}

	public static boolean isTreatable(Map<String, Object> field) {
		if (field == null) {
			return false;
		}
		if (!StringUtils.hasText(asString(field.get("javaName")))
				&& !StringUtils.hasText(asString(field.get("dbName")))) {
			return false;
		}
		if (isDisabled(field) || !isVisible(field)) {
			return false;
		}
		return true;
	}

	public static boolean isDisabled(Map<String, Object> field) {
		if (flagYes(field.get("systemRestrict"))) {
			return true;
		}
		String fieldType = asString(field.get("fieldType"));
		return fieldType != null && "HIDDEN".equalsIgnoreCase(fieldType.trim());
	}

	public static boolean isVisible(Map<String, Object> field) {
		String visible = asString(field.get("visible"));
		return visible == null || !"N".equalsIgnoreCase(visible.trim());
	}

	public static boolean isRequired(Map<String, Object> field) {
		return flagYes(field.get("required")) || flagYes(field.get("isMandatory"));
	}

	/** Visible on the form, but the user cannot change it. Driven by ui-config, not systemRestrict. */
	public static boolean isReadOnly(Map<String, Object> field) {
		if (field == null) {
			return false;
		}
		if (flagYes(field.get("disabled")) || Boolean.TRUE.equals(field.get("disabled"))) {
			return true;
		}
		JsonNode node = attributeNode(field, "disabled");
		return node != null && (node.asBoolean(false) || flagYes(node.asText()));
	}

	public static String defaultValue(Map<String, Object> field) {
		if (field == null) {
			return null;
		}
		String direct = asString(field.get("defaultValue"));
		if (direct != null) {
			return direct;
		}
		JsonNode node = attributeNode(field, "defaultValue");
		return node == null || node.isNull() ? null : asString(node.asText());
	}

	public static boolean isPassword(Map<String, Object> field) {
		String fieldType = asString(field.get("fieldType"));
		if (fieldType != null && "PASSWORD".equalsIgnoreCase(fieldType.trim())) {
			return true;
		}
		String javaName = asString(field.get("javaName"));
		String dbName = asString(field.get("dbName"));
		return containsPassword(javaName) || containsPassword(dbName);
	}

	public static boolean isSecret(Map<String, Object> field) {
		if (field == null) {
			return false;
		}
		if (isPassword(field)) {
			return true;
		}
		return isSecretName(asString(field.get("javaName"))) || isSecretName(asString(field.get("dbName")));
	}

	public static boolean isSecretName(String name) {
		if (name == null) {
			return false;
		}
		String normalized = name.toLowerCase(Locale.ROOT).replace("_", "");
		return normalized.contains("password") || normalized.contains("twofactorsecret");
	}

	public static boolean isEmail(Map<String, Object> field) {
		String fieldType = asString(field.get("fieldType"));
		if (fieldType != null && "EMAIL".equalsIgnoreCase(fieldType.trim())) {
			return true;
		}
		return containsToken(field, "email");
	}

	public static boolean isPhone(Map<String, Object> field) {
		String fieldType = asString(field.get("fieldType"));
		if (fieldType != null) {
			String type = fieldType.trim().toUpperCase(Locale.ROOT);
			if ("PHONE".equals(type) || "MOBILE".equals(type) || "TEL".equals(type)) {
				return true;
			}
		}
		return containsToken(field, "phone") || containsToken(field, "mobile");
	}

	public static boolean isValidEmail(String value) {
		return value != null && EMAIL_PATTERN.matcher(value.trim()).matches();
	}

	public static boolean isValidPhone(String value) {
		return value != null && PHONE_PATTERN.matcher(value.trim()).matches();
	}

	public static SizeLimit parseFieldSize(Object fieldSize) {
		String text = asString(fieldSize);
		if (text == null) {
			return SizeLimit.none();
		}
		String normalized = text.replace(" ", "");
		if (normalized.matches("^[0-9]+-[0-9]+$")) {
			String[] parts = normalized.split("-");
			Integer min = parsePositive(parts[0]);
			Integer max = parsePositive(parts[1]);
			if (min != null && max != null && min > max) {
				return new SizeLimit(max, min);
			}
			return new SizeLimit(min, max);
		}
		if (normalized.matches("^[0-9]+,[0-9]+$")) {
			String[] parts = normalized.split(",");
			Integer min = parsePositive(parts[0]);
			Integer max = parsePositive(parts[1]);
			if (min != null && max != null && min > max) {
				return new SizeLimit(max, min);
			}
			return new SizeLimit(min, max);
		}
		return new SizeLimit(null, parsePositive(normalized));
	}

	public record SizeLimit(Integer min, Integer max) {
		public static SizeLimit none() {
			return new SizeLimit(null, null);
		}
	}

	public static boolean isLoginEntity(Map<String, Object> entity, String publicLoginEntity) {
		if (entity == null) {
			return false;
		}
		String login = publicLoginEntity == null ? "USER_LOGIN" : publicLoginEntity;
		return equalsIgnoreCase(login, asString(entity.get("entityName")))
				|| equalsIgnoreCase(login, asString(entity.get("name")))
				|| equalsIgnoreCase("USER_LOGIN", asString(entity.get("entityName")));
	}

	public static String asString(Object value) {
		if (value == null) {
			return null;
		}
		String text = value.toString().trim();
		return text.isEmpty() ? null : text;
	}

	public static boolean flagYes(Object value) {
		String text = asString(value);
		return text != null && "Y".equalsIgnoreCase(text);
	}

	private static final ObjectMapper ATTRIBUTE_MAPPER = new ObjectMapper();

	private static final Pattern EMAIL_PATTERN = Pattern
			.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

	private static JsonNode attributeNode(Map<String, Object> field, String key) {
		String json = asString(field.get("attributeJson"));
		if (json == null) {
			return null;
		}
		try {
			JsonNode root = ATTRIBUTE_MAPPER.readTree(json);
			return root == null ? null : root.get(key);
		} catch (Exception ex) {
			return null;
		}
	}
	private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+?[0-9]+$");

	private static boolean containsPassword(String value) {
		return value != null && value.toLowerCase(Locale.ROOT).contains("password");
	}

	private static boolean containsToken(Map<String, Object> field, String token) {
		return containsIgnoreCase(asString(field.get("javaName")), token)
				|| containsIgnoreCase(asString(field.get("dbName")), token)
				|| containsIgnoreCase(asString(field.get("prompt")), token);
	}

	private static boolean containsIgnoreCase(String value, String token) {
		return value != null && value.toLowerCase(Locale.ROOT).contains(token);
	}

	private static Integer parsePositive(String value) {
		try {
			int parsed = Integer.parseInt(value);
			return parsed > 0 ? parsed : null;
		} catch (NumberFormatException ex) {
			return null;
		}
	}

	private static boolean equalsIgnoreCase(String left, String right) {
		return left != null && right != null && left.equalsIgnoreCase(right);
	}
}
