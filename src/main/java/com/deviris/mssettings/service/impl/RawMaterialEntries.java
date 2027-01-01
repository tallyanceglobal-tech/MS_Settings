package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.service.CurrentUserService;
import com.deviris.mssettings.service.UiConfigCacheService;
import com.deviris.mssettings.service.impl.ReportSupport.Header;
import com.deviris.mssettings.service.impl.TableSchemaService.TableSchema;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

import static com.deviris.mssettings.service.impl.ReportSupport.page;
import static com.deviris.mssettings.service.impl.ReportSupport.text;

@Service
public class RawMaterialEntries {

	static final String ENTITY = "RAW_MATERIAL_ENTRY";
	private static final String FILTER = "FILTER";
	private static final String HEADER = "HEADER";
	private static final String COLUMN = "COLUMN";

	private final UiConfigCacheService uiConfig;
	private final ReportSupport support;
	private final ProductionStore store;
	private final CurrentUserService currentUser;
	private final ObjectMapper mapper;

	public RawMaterialEntries(UiConfigCacheService uiConfig, ReportSupport support, ProductionStore store,
			CurrentUserService currentUser, ObjectMapper mapper) {
		this.uiConfig = uiConfig;
		this.support = support;
		this.store = store;
		this.currentUser = currentUser;
		this.mapper = mapper;
	}

	record Field(String javaName, String column, String prompt, String position, boolean required, String fieldType,
			Map<String, Object> attrs) {

		boolean isDate() {
			return "DATE".equalsIgnoreCase(fieldType);
		}

		boolean isNumber() {
			return "NUMERIC_TEXT_BOX".equalsIgnoreCase(fieldType) || "NUMBER".equalsIgnoreCase(fieldType);
		}
	}

	record Setup(String table, String typeColumn, String orderColumn, String orderNumberColumn, String type,
			List<Field> fields, Map<String, Object> messages) {

		List<Field> at(String position) {
			return fields.stream().filter(field -> position.equals(field.position())).toList();
		}

		String message(String key, String fallback) {
			String value = text(messages.get(key));
			return StringUtils.hasText(value) ? value : fallback;
		}
	}

	@Transactional(readOnly = true)
	public Map<String, Object> sections(String search, Integer page, Integer size) {
		Long tenantId = support.tenant();
		String query = StringUtils.hasText(search) ? search.trim().toLowerCase(Locale.ROOT) : null;
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : support.sectionMaster(tenantId)) {
			if (query == null || text(row.get("code")).toLowerCase(Locale.ROOT).contains(query)
					|| text(row.get("name")).toLowerCase(Locale.ROOT).contains(query)) {
				rows.add(row);
			}
		}
		return page(rows, page, size == null ? 50 : size);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> records(String type, Map<String, String> params) {
		Long tenantId = support.tenant();
		Setup setup = setup(type);
		TableSchema schema = schema(setup);
		Map<String, Object> filters = new LinkedHashMap<>();
		for (Field field : setup.at(FILTER)) {
			filters.put(field.javaName(), params == null ? null : params.get(field.javaName()));
		}
		requireFilters(setup, filters);
		List<Object> args = new ArrayList<>(List.of(tenantId, setup.type()));
		StringBuilder sql = new StringBuilder("SELECT * FROM ").append(TableSchemaService.quote(setup.table()))
				.append(" WHERE tenant_id = ? AND LOWER(").append(TableSchemaService.quote(setup.typeColumn()))
				.append(") = LOWER(?)");
		for (Field field : setup.at(FILTER)) {
			if (field.column() == null || !schema.hasColumn(field.column())) {
				continue;
			}
			Object value = filters.get(field.javaName());
			if (value == null || !StringUtils.hasText(String.valueOf(value))) {
				continue;
			}
			sql.append(" AND ").append(TableSchemaService.quote(field.column())).append(" = ?");
			args.add(ProductionStore.coerce(schema.column(field.column()), value));
		}
		String id = schema.idColumn();
		sql.append(" ORDER BY ").append(TableSchemaService.quote(id)).append(" DESC");
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : support.jdbc().queryForList(sql.toString(), args.toArray())) {
			rows.add(output(setup, id, row));
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("type", setup.type());
		result.put("rows", rows);
		result.put("count", rows.size());
		return result;
	}

	@Transactional
	public Map<String, Object> save(Map<String, Object> body) {
		Long tenantId = support.tenant();
		Map<String, Object> request = body == null ? Map.of() : body;
		Setup setup = setup(text(request.get("type")));
		TableSchema schema = schema(setup);
		Map<String, Object> values = map(request.get("values"));
		requireFilters(setup, values);
		Map<String, Object> base = new LinkedHashMap<>();
		for (Field field : setup.at(FILTER)) {
			put(base, schema, field, values.get(field.javaName()));
		}
		for (Field field : setup.at(HEADER)) {
			put(base, schema, field, check(setup, field, values.get(field.javaName()), ""));
		}
		base.put(setup.typeColumn(), setup.type());
		orderNumber(setup, schema, tenantId, base);
		List<Map<String, Object>> lines = new ArrayList<>();
		Object raw = request.get("lines");
		if (raw instanceof List<?> list) {
			for (Object item : list) {
				Map<String, Object> line = map(item);
				if (!blank(setup, line)) {
					lines.add(line);
				}
			}
		}
		if (lines.isEmpty()) {
			throw new InvalidRequestException(setup.message("noLines", "Please add at least one entry row."));
		}
		Long userId = currentUser.requireCurrentUserId();
		List<Map<String, Object>> rows = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			rows.add(lineValues(setup, schema, tenantId, lines.get(i), "Row " + (i + 1) + ": "));
		}
		List<Long> ids = new ArrayList<>();
		for (Map<String, Object> row : rows) {
			Map<String, Object> merged = new LinkedHashMap<>(base);
			merged.putAll(row);
			ids.add(store.insert(schema, merged, tenantId, userId));
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("saved", ids.size());
		result.put("ids", ids);
		return result;
	}

	@Transactional
	public Map<String, Object> update(Long id, Map<String, Object> body) {
		Long tenantId = support.tenant();
		Map<String, Object> request = body == null ? Map.of() : body;
		String type = existing(id, tenantId, text(request.get("type")));
		Setup setup = setup(type);
		TableSchema schema = schema(setup);
		Map<String, Object> values = map(request.get("values"));
		Map<String, Object> row = new LinkedHashMap<>();
		for (Field field : setup.at(HEADER)) {
			if (values.containsKey(field.javaName())) {
				put(row, schema, field, check(setup, field, values.get(field.javaName()), ""));
			}
		}
		row.putAll(lineValues(setup, schema, tenantId, values, ""));
		store.update(schema, id, row, currentUser.requireCurrentUserId());
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("id", id);
		result.put("updated", true);
		return result;
	}

	@Transactional
	public Map<String, Object> delete(Long id, String type) {
		Long tenantId = support.tenant();
		Setup setup = setup(existing(id, tenantId, type));
		store.delete(schema(setup), id);
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("id", id);
		result.put("deleted", true);
		return result;
	}

	private String existing(Long id, Long tenantId, String type) {
		if (id == null) {
			throw new InvalidRequestException("Please select a row.");
		}
		Setup setup = setup(type);
		TableSchema schema = schema(setup);
		List<String> found = support.jdbc().queryForList(
				"SELECT " + TableSchemaService.quote(setup.typeColumn()) + " FROM " + TableSchemaService.quote(setup.table())
						+ " WHERE " + TableSchemaService.quote(schema.idColumn()) + " = ? AND tenant_id = ?",
				String.class, id, tenantId);
		if (found.isEmpty()) {
			throw new ResourceNotFoundException(setup.message("notFound", "This entry was not found. Please search again."));
		}
		return StringUtils.hasText(found.get(0)) ? found.get(0) : setup.type();
	}

	private Map<String, Object> lineValues(Setup setup, TableSchema schema, Long tenantId, Map<String, Object> line,
			String prefix) {
		Map<String, Object> row = new LinkedHashMap<>();
		for (Field field : setup.at(COLUMN)) {
			if (Boolean.TRUE.equals(readOnly(field))) {
				continue;
			}
			put(row, schema, field, check(setup, field, line.get(field.javaName()), prefix));
		}
		for (Field field : setup.at(COLUMN)) {
			Map<String, Object> fills = map(field.attrs().get("fills"));
			if (fills.isEmpty()) {
				continue;
			}
			String code = text(line.get(field.javaName()));
			Map<String, Object> section = sectionByCode(tenantId, code);
			if (StringUtils.hasText(code) && section == null) {
				throw new InvalidRequestException(prefix + field.prompt() + " " + code + " is not in the section master.");
			}
			for (Map.Entry<String, Object> fill : fills.entrySet()) {
				Field target = setup.fields().stream().filter(f -> f.javaName().equals(fill.getKey())).findFirst().orElse(null);
				if (target != null) {
					put(row, schema, target, section == null ? null : section.get(text(fill.getValue())));
				}
			}
		}
		return row;
	}

	private Map<String, Object> sectionByCode(Long tenantId, String code) {
		if (!StringUtils.hasText(code)) {
			return null;
		}
		for (Map<String, Object> section : support.sectionMaster(tenantId)) {
			if (code.trim().equalsIgnoreCase(text(section.get("code")))) {
				return section;
			}
		}
		return null;
	}

	private boolean blank(Setup setup, Map<String, Object> line) {
		for (Field field : setup.at(COLUMN)) {
			if (Boolean.TRUE.equals(readOnly(field)) || StringUtils.hasText(text(field.attrs().get("defaultValue")))) {
				continue;
			}
			if (StringUtils.hasText(text(line.get(field.javaName())))) {
				return false;
			}
		}
		return true;
	}

	private Object check(Setup setup, Field field, Object raw, String prefix) {
		String value = raw == null ? "" : String.valueOf(raw).trim();
		String label = prefix + field.prompt();
		if (value.isEmpty()) {
			String fallback = text(field.attrs().get("defaultValue"));
			if (StringUtils.hasText(fallback)) {
				return fallback;
			}
			if (field.required()) {
				throw new InvalidRequestException(label + " is required.");
			}
			return null;
		}
		Integer max = integer(field.attrs().get("maxLength"));
		if (max != null && value.length() > max) {
			throw new InvalidRequestException(label + " cannot exceed " + max + " characters.");
		}
		String pattern = text(field.attrs().get("pattern"));
		if (StringUtils.hasText(pattern)) {
			try {
				if (!Pattern.compile(pattern).matcher(value).matches()) {
					throw new InvalidRequestException(prefix + message(field, "patternMessage", field.prompt() + " has characters that are not allowed."));
				}
			} catch (PatternSyntaxException ex) {
				throw new InvalidRequestException("The pattern set for " + field.prompt() + " is not valid.");
			}
		}
		if (field.isNumber()) {
			BigDecimal number;
			try {
				number = new BigDecimal(value);
			} catch (NumberFormatException ex) {
				throw new InvalidRequestException("Please enter a valid number for " + label + ".");
			}
			BigDecimal min = decimal(field.attrs().get("min"));
			if (min != null && number.compareTo(min) < 0) {
				throw new InvalidRequestException(prefix + message(field, "minMessage", field.prompt() + " cannot be less than " + min.toPlainString() + "."));
			}
			if (field.required() && Boolean.TRUE.equals(field.attrs().get("positive")) && number.signum() <= 0) {
				throw new InvalidRequestException(prefix + message(field, "positiveMessage", field.prompt() + " must be more than 0."));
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
			return date.toString();
		}
		return value;
	}

	private static String message(Field field, String key, String fallback) {
		String value = text(field.attrs().get(key));
		return StringUtils.hasText(value) ? value : fallback;
	}

	private void requireFilters(Setup setup, Map<String, Object> values) {
		for (Field field : setup.at(FILTER)) {
			Object value = values.get(field.javaName());
			if (field.required() && (value == null || !StringUtils.hasText(String.valueOf(value)))) {
				throw new InvalidRequestException(setup.message("selectFilters", "Please select " + field.prompt() + "."));
			}
		}
	}

	private void orderNumber(Setup setup, TableSchema schema, Long tenantId, Map<String, Object> row) {
		if (setup.orderColumn() == null) {
			return;
		}
		Object orderId = row.get(setup.orderColumn());
		if (orderId == null) {
			return;
		}
		Long id = ReportSupport.asLong(orderId);
		Header header = support.requireHeaders(tenantId, List.of(id)).values().iterator().next();
		row.put(setup.orderColumn(), id);
		if (setup.orderNumberColumn() != null && schema.hasColumn(setup.orderNumberColumn())) {
			row.put(setup.orderNumberColumn(), header.orderNumber());
		}
	}

	private static void put(Map<String, Object> row, TableSchema schema, Field field, Object value) {
		if (field.column() != null && schema.hasColumn(field.column())) {
			row.put(field.column(), value == null || (value instanceof String s && s.isBlank()) ? null : value);
		}
	}

	private Map<String, Object> output(Setup setup, String idColumn, Map<String, Object> row) {
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("id", row.get(idColumn));
		for (Field field : setup.fields()) {
			if (field.column() == null || !row.containsKey(field.column())) {
				continue;
			}
			Object value = row.get(field.column());
			if (value instanceof java.sql.Date date) {
				value = date.toLocalDate().toString();
			} else if (value instanceof BigDecimal decimal) {
				value = decimal.stripTrailingZeros().toPlainString();
			}
			out.put(field.javaName(), value);
		}
		return out;
	}

	private TableSchema schema(Setup setup) {
		if (!support.tableExists(setup.table())) {
			throw new InvalidRequestException("The table " + setup.table() + " is not set up yet.");
		}
		TableSchema schema = support.schema(setup.table());
		if (!schema.hasColumn("tenant_id") || !schema.hasColumn(setup.typeColumn())) {
			throw new InvalidRequestException("The table " + setup.table() + " needs tenant_id and " + setup.typeColumn() + " columns.");
		}
		return schema;
	}

	@SuppressWarnings("unchecked")
	private Setup setup(String type) {
		Object config = uiConfig.getUiConfig(null, ENTITY);
		if (!(config instanceof Map<?, ?> entity)) {
			throw new InvalidRequestException("Raw material entry is not set up yet.");
		}
		Map<String, Object> attrs = json(entity.get("attributeJson"));
		String table = identifier(attrs.get("tableName"), "raw_material_entry");
		String typeColumn = identifier(attrs.get("typeColumn"), "receipt_type");
		String orderColumn = identifier(attrs.get("orderColumn"), null);
		String orderNumberColumn = identifier(attrs.get("orderNumberColumn"), null);
		Map<String, Object> messages = map(attrs.get("messages"));
		Object tabs = entity.get("tabs");
		List<Map<String, Object>> tabList = tabs instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();
		String wanted = StringUtils.hasText(type) ? type.trim() : null;
		for (Map<String, Object> tab : tabList) {
			if ("N".equalsIgnoreCase(text(tab.get("visible")))) {
				continue;
			}
			Map<String, Object> tabAttrs = json(tab.get("attributeJson"));
			String tabType = text(tabAttrs.get("receiptType"));
			if (!StringUtils.hasText(tabType) || (wanted != null && !tabType.equalsIgnoreCase(wanted))) {
				continue;
			}
			List<Field> fields = new ArrayList<>();
			Object rawFields = tab.get("fields");
			if (rawFields instanceof List<?> list) {
				for (Object item : list) {
					Map<String, Object> field = (Map<String, Object>) item;
					String javaName = text(field.get("javaName"));
					if (!StringUtils.hasText(javaName) || "N".equalsIgnoreCase(text(field.get("visible")))) {
						continue;
					}
					String column = text(field.get("dbName"));
					if (StringUtils.hasText(column)) {
						TableSchemaService.requireIdentifier(column, "column");
						column = column.toLowerCase(Locale.ROOT);
					} else {
						column = null;
					}
					Map<String, Object> fieldAttrs = json(field.get("attributeJson"));
					if ("N".equalsIgnoreCase(text(fieldAttrs.get("save")))) {
						column = null;
					}
					fields.add(new Field(javaName, column, text(field.get("prompt")),
							text(field.get("fieldPosition")).toUpperCase(Locale.ROOT),
							"Y".equalsIgnoreCase(text(field.get("required"))), text(field.get("fieldType")), fieldAttrs));
				}
			}
			return new Setup(table, typeColumn, orderColumn, orderNumberColumn, tabType.toLowerCase(Locale.ROOT), fields,
					messages);
		}
		throw new InvalidRequestException(text(messages.get("chooseType")).isEmpty() ? "Please choose Receipt or Transfer."
				: text(messages.get("chooseType")));
	}

	private static Boolean readOnly(Field field) {
		Object disabled = field.attrs().get("disabled");
		return disabled != null && ("Y".equalsIgnoreCase(String.valueOf(disabled)) || Boolean.TRUE.equals(disabled));
	}

	private static String identifier(Object raw, String fallback) {
		String value = text(raw);
		if (!StringUtils.hasText(value)) {
			return fallback;
		}
		TableSchemaService.requireIdentifier(value, "name");
		return value.toLowerCase(Locale.ROOT);
	}

	private Map<String, Object> json(Object raw) {
		if (raw instanceof Map<?, ?>) {
			return map(raw);
		}
		String value = text(raw);
		if (!StringUtils.hasText(value)) {
			return Map.of();
		}
		try {
			return mapper.readValue(value, new TypeReference<Map<String, Object>>() {
			});
		} catch (Exception ex) {
			return Map.of();
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> map(Object raw) {
		if (raw instanceof Map<?, ?> value) {
			Map<String, Object> out = new LinkedHashMap<>();
			value.forEach((k, v) -> out.put(String.valueOf(k), v));
			return out;
		}
		return Map.of();
	}

	private static Integer integer(Object raw) {
		BigDecimal value = decimal(raw);
		return value == null ? null : value.intValue();
	}

	private static BigDecimal decimal(Object raw) {
		String value = text(raw);
		if (!StringUtils.hasText(value)) {
			return null;
		}
		try {
			return new BigDecimal(value);
		} catch (NumberFormatException ex) {
			return null;
		}
	}
}
