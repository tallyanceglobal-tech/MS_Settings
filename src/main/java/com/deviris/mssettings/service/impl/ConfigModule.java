package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.UiConfigCacheService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import static com.deviris.mssettings.service.impl.ReportSupport.text;

@Service
public class ConfigModule {

	private final UiConfigCacheService uiConfig;
	private final ObjectMapper mapper;

	public ConfigModule(UiConfigCacheService uiConfig, ObjectMapper mapper) {
		this.uiConfig = uiConfig;
		this.mapper = mapper;
	}

	public record Field(String javaName, String column, String prompt, String position, boolean required,
			String fieldType, Map<String, Object> attrs) {

		boolean isDate() {
			return "DATE".equalsIgnoreCase(fieldType);
		}

		boolean isNumber() {
			return "NUMERIC_TEXT_BOX".equalsIgnoreCase(fieldType) || "NUMBER".equalsIgnoreCase(fieldType);
		}

		String attr(String key) {
			return text(attrs.get(key));
		}
	}

	public record Tab(String name, String prompt, Map<String, Object> attrs, List<Field> fields) {

		List<Field> at(String position) {
			return fields.stream().filter(field -> position.equalsIgnoreCase(field.position())).toList();
		}

		Field field(String javaName) {
			return fields.stream().filter(field -> field.javaName().equals(javaName)).findFirst().orElse(null);
		}

		String attr(String key) {
			return text(attrs.get(key));
		}

		String label(String key, String fallback) {
			String value = text(map(attrs.get("labels")).get(key));
			return StringUtils.hasText(value) ? value : fallback;
		}
	}

	public record Module(String entity, String name, Map<String, Object> attrs, List<Tab> tabs) {

		Tab tab(String view) {
			for (Tab tab : tabs) {
				if (view.equalsIgnoreCase(tab.attr("view"))) {
					return tab;
				}
			}
			throw new InvalidRequestException(message("notSetUp", name + " is not set up for " + view + "."));
		}

		String attr(String key) {
			return text(attrs.get(key));
		}

		String message(String key, String fallback) {
			String value = text(map(attrs.get("messages")).get(key));
			return StringUtils.hasText(value) ? value : fallback;
		}

		String label(String key, String fallback) {
			String value = text(map(attrs.get("labels")).get(key));
			return StringUtils.hasText(value) ? value : fallback;
		}

		String table(String key, String fallback) {
			return identifier(attrs.get(key), fallback);
		}
	}

	@SuppressWarnings("unchecked")
	public Module load(String entityName) {
		Object config = uiConfig.getUiConfig(null, entityName);
		if (!(config instanceof Map<?, ?> entity)) {
			throw new InvalidRequestException("This screen is not set up yet.");
		}
		Map<String, Object> attrs = json(entity.get("attributeJson"));
		List<Tab> tabs = new ArrayList<>();
		Object rawTabs = entity.get("tabs");
		if (rawTabs instanceof List<?> list) {
			for (Object item : list) {
				Map<String, Object> tab = (Map<String, Object>) item;
				if ("N".equalsIgnoreCase(text(tab.get("visible")))) {
					continue;
				}
				tabs.add(new Tab(text(tab.get("tabName")), text(tab.get("prompt")), json(tab.get("attributeJson")),
						fields(tab.get("fields"))));
			}
		}
		return new Module(entityName, text(entity.get("name")), attrs, tabs);
	}

	@SuppressWarnings("unchecked")
	private List<Field> fields(Object raw) {
		List<Field> fields = new ArrayList<>();
		if (!(raw instanceof List<?> list)) {
			return fields;
		}
		List<Map<String, Object>> ordered = new ArrayList<>();
		for (Object item : list) {
			ordered.add((Map<String, Object>) item);
		}
		ordered.sort((a, b) -> Integer.compare(order(a.get("fieldSeqNo")), order(b.get("fieldSeqNo"))));
		for (Map<String, Object> field : ordered) {
			String javaName = text(field.get("javaName"));
			if (!StringUtils.hasText(javaName) || "N".equalsIgnoreCase(text(field.get("visible")))) {
				continue;
			}
			String column = text(field.get("dbName"));
			Map<String, Object> attrs = json(field.get("attributeJson"));
			if (StringUtils.hasText(column) && !"N".equalsIgnoreCase(text(attrs.get("save")))) {
				TableSchemaService.requireIdentifier(column, "column");
				column = column.toLowerCase(Locale.ROOT);
			} else {
				column = null;
			}
			fields.add(new Field(javaName, column, text(field.get("prompt")),
					text(field.get("fieldPosition")).toUpperCase(Locale.ROOT),
					"Y".equalsIgnoreCase(text(field.get("required"))), text(field.get("fieldType")), attrs));
		}
		return fields;
	}

	private static int order(Object raw) {
		BigDecimal value = decimal(raw);
		return value == null ? 0 : value.intValue();
	}

	public Object check(Field field, Object raw, String prefix) {
		String value = raw == null ? "" : String.valueOf(raw).trim();
		String label = prefix + field.prompt();
		if (value.isEmpty()) {
			String fallback = field.attr("defaultValue");
			if (StringUtils.hasText(fallback)) {
				return field.isNumber() ? new BigDecimal(fallback) : fallback;
			}
			if (field.required()) {
				throw new InvalidRequestException(label + " is required.");
			}
			return null;
		}
		BigDecimal max = decimal(field.attrs().get("maxLength"));
		if (max != null && value.length() > max.intValue()) {
			throw new InvalidRequestException(label + " cannot exceed " + max.intValue() + " characters.");
		}
		String pattern = field.attr("pattern");
		if (StringUtils.hasText(pattern)) {
			try {
				if (!Pattern.compile(pattern).matcher(value).matches()) {
					throw new InvalidRequestException(prefix + message(field, "patternMessage",
							field.prompt() + " has characters that are not allowed."));
				}
			} catch (PatternSyntaxException ex) {
				throw new InvalidRequestException("The pattern set for " + field.prompt() + " is not valid.");
			}
		}
		if (field.isNumber()) {
			BigDecimal number;
			try {
				number = new BigDecimal(value.replace(",", ""));
			} catch (NumberFormatException ex) {
				throw new InvalidRequestException("Please enter a valid number for " + label + ".");
			}
			BigDecimal min = decimal(field.attrs().get("min"));
			if (min != null && number.compareTo(min) < 0) {
				throw new InvalidRequestException(prefix + message(field, "minMessage",
						field.prompt() + " cannot be less than " + min.toPlainString() + "."));
			}
			BigDecimal top = decimal(field.attrs().get("max"));
			if (top != null && number.compareTo(top) > 0) {
				throw new InvalidRequestException(prefix + message(field, "maxMessage",
						field.prompt() + " cannot be more than " + top.toPlainString() + "."));
			}
			return number;
		}
		if (field.isDate()) {
			LocalDate date;
			try {
				date = LocalDate.parse(value.length() >= 10 ? value.substring(0, 10) : value);
			} catch (DateTimeParseException ex) {
				throw new InvalidRequestException("Please enter a valid date for " + label + ".");
			}
			if (Boolean.TRUE.equals(field.attrs().get("noFuture")) && date.isAfter(LocalDate.now())) {
				throw new InvalidRequestException(label + " cannot be a future date.");
			}
			return date;
		}
		return value;
	}

	private static String message(Field field, String key, String fallback) {
		String value = field.attr(key);
		return StringUtils.hasText(value) ? value : fallback;
	}

	public Map<String, Object> json(Object raw) {
		if (raw instanceof Map<?, ?>) {
			return map(raw);
		}
		String value = text(raw);
		if (!StringUtils.hasText(value)) {
			return new LinkedHashMap<>();
		}
		try {
			return mapper.readValue(value, new TypeReference<LinkedHashMap<String, Object>>() {
			});
		} catch (Exception ex) {
			return new LinkedHashMap<>();
		}
	}

	public String write(Object value) {
		try {
			return mapper.writeValueAsString(value);
		} catch (Exception ex) {
			throw new InvalidRequestException("Could not save the details.");
		}
	}

	static Map<String, Object> map(Object raw) {
		Map<String, Object> out = new LinkedHashMap<>();
		if (raw instanceof Map<?, ?> value) {
			value.forEach((k, v) -> out.put(String.valueOf(k), v));
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	static List<Map<String, Object>> maps(Object raw) {
		List<Map<String, Object>> out = new ArrayList<>();
		if (raw instanceof List<?> list) {
			for (Object item : list) {
				if (item instanceof Map<?, ?>) {
					out.add(map(item));
				}
			}
		}
		return out;
	}

	static List<String> strings(Object raw) {
		List<String> out = new ArrayList<>();
		if (raw instanceof List<?> list) {
			for (Object item : list) {
				String value = text(item);
				if (StringUtils.hasText(value)) {
					out.add(value);
				}
			}
		}
		return out;
	}

	static BigDecimal decimal(Object raw) {
		if (raw instanceof BigDecimal value) {
			return value;
		}
		if (raw instanceof Number number) {
			return new BigDecimal(number.toString());
		}
		String value = text(raw).replace(",", "");
		if (!StringUtils.hasText(value)) {
			return null;
		}
		try {
			return new BigDecimal(value);
		} catch (NumberFormatException ex) {
			return null;
		}
	}

	static String identifier(Object raw, String fallback) {
		String value = text(raw);
		if (!StringUtils.hasText(value)) {
			return fallback;
		}
		TableSchemaService.requireIdentifier(value, "name");
		return value.toLowerCase(Locale.ROOT);
	}

	static String dateText(Object value) {
		if (value instanceof java.sql.Date date) {
			return date.toLocalDate().toString();
		}
		if (value instanceof java.sql.Timestamp stamp) {
			return stamp.toLocalDateTime().toLocalDate().toString();
		}
		if (value instanceof LocalDate date) {
			return date.toString();
		}
		String text = text(value);
		return text.length() >= 10 && text.charAt(4) == '-' ? text.substring(0, 10) : text;
	}
}
