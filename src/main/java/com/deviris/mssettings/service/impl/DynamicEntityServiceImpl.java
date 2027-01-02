package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.CoreUser;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.service.CurrentUserService;
import com.deviris.mssettings.service.DynamicEntityService;
import com.deviris.mssettings.service.EntityFieldRules;
import com.deviris.mssettings.service.EntityFieldValidator;
import com.deviris.mssettings.service.ResponseFieldFilter;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.UiConfigCacheService;
import com.deviris.mssettings.service.impl.TableSchemaService.ColumnSchema;
import com.deviris.mssettings.service.impl.TableSchemaService.TableSchema;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class DynamicEntityServiceImpl implements DynamicEntityService {

	private final UiConfigCacheService uiConfigCacheService;
	private final EntityTableResolver entityTableResolver;
	private final TableSchemaService tableSchemaService;
	private final RoleAccessService roleAccessService;
	private final CurrentUserService currentUserService;
	private final PasswordEncoder passwordEncoder;
	private final JdbcTemplate jdbcTemplate;
	private static final int MAX_BULK_ROWS = 5000;

	private final ResponseFieldFilter responseFieldFilter;
	private final ObjectMapper objectMapper;
	private final String publicLoginEntity;
	private final ProductionCache productionCache;

	public DynamicEntityServiceImpl(
			UiConfigCacheService uiConfigCacheService,
			EntityTableResolver entityTableResolver,
			TableSchemaService tableSchemaService,
			RoleAccessService roleAccessService,
			CurrentUserService currentUserService,
			PasswordEncoder passwordEncoder,
			JdbcTemplate jdbcTemplate,
			ResponseFieldFilter responseFieldFilter,
			ObjectMapper objectMapper,
			@Value("${auth.public-login-entity:USER_LOGIN}") String publicLoginEntity,
			ProductionCache productionCache) {
		this.uiConfigCacheService = uiConfigCacheService;
		this.entityTableResolver = entityTableResolver;
		this.tableSchemaService = tableSchemaService;
		this.roleAccessService = roleAccessService;
		this.currentUserService = currentUserService;
		this.passwordEncoder = passwordEncoder;
		this.jdbcTemplate = jdbcTemplate;
		this.responseFieldFilter = responseFieldFilter;
		this.objectMapper = objectMapper;
		this.publicLoginEntity = publicLoginEntity;
		this.productionCache = productionCache;
	}

	private void changed(ResolvedEntity entity) {
		try {
			productionCache.tableChanged(roleAccessService.resolveTenantIdForCurrentUser(), entity.schema.tableName());
		} catch (RuntimeException ignored) {
		}
	}

	@Override
	@Transactional(readOnly = true)
	public List<Map<String, Object>> list(String entityKey, String fields) {
		return list(entityKey, fields, null, null);
	}

	@Override
	@Transactional(readOnly = true)
	public List<Map<String, Object>> list(String entityKey, String fields, String filterField, String filterValue) {
		return list(entityKey, fields, filterField, filterValue, null);
	}

	@Override
	@Transactional(readOnly = true)
	public List<Map<String, Object>> list(
			String entityKey, String fields, String filterField, String filterValue, String search) {
		ResolvedEntity entity = resolve(entityKey, false);
		List<String> requested = requestedFields(entity, fields);
		StringBuilder sql = new StringBuilder("SELECT ")
				.append(selectClause(entity))
				.append(" FROM ")
				.append(TableSchemaService.quote(entity.schema.tableName()));
		List<Object> args = new ArrayList<>();
		boolean filtered = appendFilter(entity, sql, args, filterField, filterValue);
		filtered = appendSearch(entity, sql, args, search, filtered) || filtered;
		sql.append(tenantWhere(entity, args, filtered));
		sql.append(" ORDER BY ").append(TableSchemaService.quote(entity.schema.idColumn()));
		return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> projectRow(entity, mapRow(entity, rs), requested),
				args.toArray());
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> getById(String entityKey, String id, String fields) {
		ResolvedEntity entity = resolve(entityKey, false);
		return fetchRow(entity, id, requestedFields(entity, fields));
	}

	@Override
	@Transactional
	public Map<String, Object> create(String entityKey, Map<String, Object> body) {
		ResolvedEntity entity = resolve(entityKey, true);
		Object newId = insertRow(entity, body);
		changed(entity);
		return fetchRow(entity, String.valueOf(newId), null);
	}

	@Override
	@Transactional
	public Map<String, Object> update(String entityKey, String id, Map<String, Object> body) {
		ResolvedEntity entity = resolve(entityKey, true);
		updateRow(entity, id, body, false);
		changed(entity);
		return fetchRow(entity, id, null);
	}

	@Override
	@Transactional
	public void delete(String entityKey, String id) {
		ResolvedEntity entity = resolve(entityKey, true);
		requireDeleteAllowed(entity);
		deleteRow(entity, id);
		changed(entity);
	}

	@Override
	@Transactional
	public Map<String, Object> bulk(String entityKey, Map<String, Object> body) {
		ResolvedEntity entity = resolve(entityKey, true);
		Map<String, Object> request = body == null ? Map.of() : body;
		List<Map<String, Object>> creates = asRowList(request.get("create"), "create");
		List<Map<String, Object>> updates = asRowList(request.get("update"), "update");
		List<Object> deletes = asList(request.get("delete"), "delete");
		boolean clearBlank = Boolean.TRUE.equals(request.get("clearBlank"))
				|| "Y".equalsIgnoreCase(String.valueOf(request.get("clearBlank")));
		int total = creates.size() + updates.size() + deletes.size();
		if (total == 0) {
			throw new InvalidRequestException("Nothing to save.");
		}
		if (total > MAX_BULK_ROWS) {
			throw new InvalidRequestException("Please save at most " + MAX_BULK_ROWS + " rows at a time.");
		}
		if (!deletes.isEmpty()) {
			requireDeleteAllowed(entity);
		}

		for (int i = 0; i < deletes.size(); i++) {
			Object id = deletes.get(i);
			int row = i + 1;
			withRowContext("Delete row " + row, () -> deleteRow(entity, id == null ? null : String.valueOf(id)));
		}
		int updated = 0;
		for (int i = 0; i < updates.size(); i++) {
			Map<String, Object> rowBody = updates.get(i);
			Object id = rowBody.get("id");
			int row = i + 1;
			withRowContext("Row " + row, () -> updateRow(entity, id == null ? null : String.valueOf(id), rowBody, clearBlank));
			updated++;
		}
		List<Object> created = new ArrayList<>();
		for (int i = 0; i < creates.size(); i++) {
			Map<String, Object> rowBody = creates.get(i);
			int row = updates.size() + i + 1;
			withRowContext("Row " + row, () -> created.add(insertRow(entity, rowBody)));
		}

		changed(entity);
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("created", created);
		result.put("updated", updated);
		result.put("deleted", deletes.size());
		return result;
	}

	private Map<String, Object> fetchRow(ResolvedEntity entity, String id, List<String> requested) {
		Object typedId = convertId(entity, id);
		String sql = "SELECT " + selectClause(entity) + " FROM " + TableSchemaService.quote(entity.schema.tableName())
				+ " WHERE " + TableSchemaService.quote(entity.schema.idColumn()) + " = ?";
		List<Object> args = new ArrayList<>();
		args.add(typedId);
		sql += tenantWhere(entity, args, true);
		List<Map<String, Object>> rows = jdbcTemplate.query(sql, (rs, rowNum) -> mapRow(entity, rs), args.toArray());
		if (rows.isEmpty()) {
			throw new ResourceNotFoundException("The requested record was not found.");
		}
		return projectRow(entity, rows.get(0), requested);
	}

	private Object insertRow(ResolvedEntity entity, Map<String, Object> body) {
		Map<String, BoundValue> values = bindWritableValues(entity, body, true, false);
		applyConfiguredDefaults(entity, values);
		applyInsertSystemColumns(entity, values);

		List<String> columns = new ArrayList<>(values.keySet());
		String sql = "INSERT INTO " + TableSchemaService.quote(entity.schema.tableName())
				+ " (" + joinQuoted(columns) + ") VALUES (" + placeholders(columns.size()) + ")"
				+ " RETURNING " + TableSchemaService.quote(entity.schema.idColumn());
		Object[] args = columns.stream().map(column -> values.get(column).jdbcValue()).toArray();
		return jdbcTemplate.queryForObject(sql, Object.class, args);
	}

	private void updateRow(ResolvedEntity entity, String id, Map<String, Object> body, boolean clearBlank) {
		fetchRow(entity, id, null);
		Map<String, BoundValue> values = bindWritableValues(entity, body, false, clearBlank);
		applyUpdateSystemColumns(entity, values);
		if (values.isEmpty()) {
			return;
		}

		List<String> columns = new ArrayList<>(values.keySet());
		StringBuilder sql = new StringBuilder("UPDATE ")
				.append(TableSchemaService.quote(entity.schema.tableName()))
				.append(" SET ");
		List<Object> args = new ArrayList<>();
		for (int i = 0; i < columns.size(); i++) {
			if (i > 0) {
				sql.append(", ");
			}
			sql.append(TableSchemaService.quote(columns.get(i))).append(" = ?");
			args.add(values.get(columns.get(i)).jdbcValue());
		}
		sql.append(" WHERE ").append(TableSchemaService.quote(entity.schema.idColumn())).append(" = ?");
		args.add(convertId(entity, id));
		appendTenantAnd(entity, sql, args);
		int updated = jdbcTemplate.update(sql.toString(), args.toArray());
		if (updated == 0) {
			throw new ResourceNotFoundException("The requested record was not found.");
		}
	}

	private void deleteRow(ResolvedEntity entity, String id) {
		StringBuilder sql = new StringBuilder("DELETE FROM ")
				.append(TableSchemaService.quote(entity.schema.tableName()))
				.append(" WHERE ")
				.append(TableSchemaService.quote(entity.schema.idColumn()))
				.append(" = ?");
		List<Object> args = new ArrayList<>();
		args.add(convertId(entity, id));
		appendTenantAnd(entity, sql, args);
		if (jdbcTemplate.update(sql.toString(), args.toArray()) == 0) {
			throw new ResourceNotFoundException("The requested record was not found.");
		}
	}

	private void requireDeleteAllowed(ResolvedEntity entity) {
		if (!entityAttributeFlag(entity.config, "allowDelete")) {
			throw new InvalidRequestException("Records of this form cannot be deleted.");
		}
	}

	private boolean entityAttributeFlag(Map<String, Object> config, String flag) {
		String json = EntityFieldRules.asString(config.get("attributeJson"));
		if (json == null) {
			return false;
		}
		try {
			JsonNode node = objectMapper.readTree(json).get(flag);
			return node != null && (node.asBoolean(false) || "Y".equalsIgnoreCase(node.asText()));
		} catch (JsonProcessingException ex) {
			return false;
		}
	}

	private static void withRowContext(String context, Runnable action) {
		try {
			action.run();
		} catch (InvalidRequestException ex) {
			throw new InvalidRequestException(context + ": " + ex.getMessage());
		} catch (ResourceNotFoundException ex) {
			throw new ResourceNotFoundException(context + ": " + ex.getMessage());
		}
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> asRowList(Object value, String name) {
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Object item : asList(value, name)) {
			if (!(item instanceof Map<?, ?> map)) {
				throw new InvalidRequestException("Each " + name + " entry must be a record.");
			}
			rows.add((Map<String, Object>) map);
		}
		return rows;
	}

	private static List<Object> asList(Object value, String name) {
		if (value == null) {
			return List.of();
		}
		if (!(value instanceof List<?> list)) {
			throw new InvalidRequestException("'" + name + "' must be a list.");
		}
		return new ArrayList<>(list);
	}

	private ResolvedEntity resolve(String entityKey, boolean forWrite) {
		Map<String, Object> config = loadEntityConfig(entityKey);
		if (EntityFieldRules.isLoginEntity(config, publicLoginEntity)) {
			throw new InvalidRequestException("This form cannot be saved from here.");
		}
		String tableName = entityTableResolver.resolveTable(config);
		TableSchema schema = tableSchemaService.load(tableName);
		List<Map<String, Object>> fields = flattenFields(config);
		String parentLink = parentLinkColumn(config, schema);
		List<TreatableField> treatable = new ArrayList<>();
		for (Map<String, Object> field : fields) {
			String dbName = EntityFieldRules.asString(field.get("dbName"));
			boolean linksToParent = parentLink != null && dbName != null && parentLink.equalsIgnoreCase(dbName);
			if (!linksToParent && !EntityFieldRules.isTreatable(field)) {
				continue;
			}
			if (dbName == null) {
				continue;
			}
			String column;
			try {
				column = TableSchemaService.requireIdentifier(dbName, "column");
			} catch (InvalidRequestException ex) {
				continue;
			}
			if (!schema.hasColumn(column)) {
				continue;
			}
			treatable.add(new TreatableField(field, column, schema.column(column)));
		}
		if (forWrite && treatable.isEmpty()) {
			throw new InvalidRequestException("This form cannot be saved right now.");
		}
		return new ResolvedEntity(config, schema, fields, treatable);
	}

	/**
	 * The column that ties a child record to its parent (for example order_lines_all.order_id).
	 * The UI fills it from the parent record, so it is saved even when the field is hidden in ui_config.
	 */
	private String parentLinkColumn(Map<String, Object> config, TableSchema schema) {
		String parentEntity = EntityFieldRules.asString(config.get("parentEntity"));
		if (parentEntity == null) {
			return null;
		}
		try {
			Object parentConfig = uiConfigCacheService.getUiConfig(null, parentEntity);
			if (!(parentConfig instanceof Map<?, ?> parentMap)) {
				return null;
			}
			@SuppressWarnings("unchecked")
			String parentTable = entityTableResolver.resolveTable((Map<String, Object>) parentMap);
			String parentId = tableSchemaService.load(parentTable).idColumn();
			if (!schema.hasColumn(parentId) || parentId.equalsIgnoreCase(schema.idColumn())) {
				return null;
			}
			return parentId;
		} catch (RuntimeException ex) {
			return null;
		}
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> loadEntityConfig(String entityKey) {
		if (!StringUtils.hasText(entityKey)) {
			throw new InvalidRequestException("Please choose a form and try again.");
		}
		String key = entityKey.trim();
		Object config;
		if (key.matches("^[0-9]+$")) {
			config = uiConfigCacheService.getUiConfig(Long.parseLong(key), null);
		} else {
			config = uiConfigCacheService.getUiConfig(null, key);
		}
		if (!(config instanceof Map<?, ?> map)) {
			throw new ResourceNotFoundException("This form is not available right now.");
		}
		return (Map<String, Object>) map;
	}

	@SuppressWarnings("unchecked")
	private List<Map<String, Object>> flattenFields(Map<String, Object> config) {
		List<Map<String, Object>> fields = new ArrayList<>();
		Object tabsObj = config.get("tabs");
		if (!(tabsObj instanceof List<?> tabs)) {
			return fields;
		}
		for (Object tabObj : tabs) {
			if (!(tabObj instanceof Map<?, ?> tab)) {
				continue;
			}
			Object fieldsObj = tab.get("fields");
			if (!(fieldsObj instanceof List<?> tabFields)) {
				continue;
			}
			for (Object fieldObj : tabFields) {
				if (fieldObj instanceof Map<?, ?> field) {
					fields.add((Map<String, Object>) field);
				}
			}
		}
		return fields;
	}

	/**
	 * @param clearBlank on update, a field that is sent blank is set to NULL (never a password).
	 *                   Without it a blank value leaves the stored value unchanged.
	 */
	private Map<String, BoundValue> bindWritableValues(
			ResolvedEntity entity, Map<String, Object> body, boolean create, boolean clearBlank) {
		Map<String, Object> request = body == null ? Map.of() : body;
		Map<String, BoundValue> values = new LinkedHashMap<>();
		String idColumn = entity.schema.idColumn();

		for (TreatableField field : entity.treatable) {
			if (field.column.equals(idColumn) || field.schema.identity()) {
				continue;
			}
			boolean present = containsKey(request, field);
			Object raw = present ? lookupValue(request, field) : null;
			boolean blank = EntityFieldValidator.isBlank(raw);

			if (EntityFieldRules.isReadOnly(field.config)) {
				if (!create) {
					continue;
				}
				String defaultValue = EntityFieldRules.defaultValue(field.config);
				if (defaultValue != null) {
					raw = defaultValue;
					present = true;
					blank = false;
				}
			}

			EntityFieldValidator.validate(field.config, raw, create, present, label(field), field.schema.maxLength());

			if (!create && !present) {
				continue;
			}
			if (present && blank && clearBlank && !create && !EntityFieldRules.isPassword(field.config)) {
				values.put(field.column, new BoundValue(null));
				continue;
			}
			if (!present || blank) {
				continue;
			}

			Object converted = convertAndValidate(field, raw);
			if (EntityFieldRules.isPassword(field.config) && converted instanceof String password) {
				converted = passwordEncoder.encode(password);
			}
			values.put(field.column, new BoundValue(converted));
		}
		return values;
	}

	/** On create, fill any ui-config defaultValue that the request left blank, including hidden fields. */
	private void applyConfiguredDefaults(ResolvedEntity entity, Map<String, BoundValue> values) {
		String idColumn = entity.schema.idColumn();
		for (Map<String, Object> field : entity.fields) {
			String defaultValue = EntityFieldRules.defaultValue(field);
			if (defaultValue == null) {
				continue;
			}
			String dbName = EntityFieldRules.asString(field.get("dbName"));
			if (dbName == null) {
				continue;
			}
			String column;
			try {
				column = TableSchemaService.requireIdentifier(dbName, "column");
			} catch (InvalidRequestException ex) {
				continue;
			}
			if (column.equals(idColumn) || !entity.schema.hasColumn(column) || values.containsKey(column)) {
				continue;
			}
			TreatableField treatable = new TreatableField(field, column, entity.schema.column(column));
			values.put(column, new BoundValue(convertAndValidate(treatable, defaultValue)));
		}
	}

	private Object convertAndValidate(TreatableField field, Object raw) {
		String label = label(field);
		String dataType = normalizeDataType(field);
		Integer maxLength = maxLength(field);

		if (raw instanceof Map || raw instanceof List) {
			throw new InvalidRequestException(label + " has an invalid value.");
		}

		return switch (dataType) {
			case "number" -> convertNumber(label, raw, maxLength);
			case "boolean" -> booleanForColumn(field, (Boolean) convertBoolean(label, raw));
			case "date" -> convertDate(label, raw, field.schema);
			default -> convertString(field, label, raw, maxLength);
		};
	}

	private Object booleanForColumn(TreatableField field, Boolean value) {
		String dbType = field.schema.dataType() == null ? "" : field.schema.dataType().toLowerCase(Locale.ROOT);
		if (!dbType.contains("char") && !dbType.contains("text")) {
			return value;
		}
		String checked = fieldAttribute(field.config, "checkedValue");
		String unchecked = fieldAttribute(field.config, "uncheckedValue");
		return Boolean.TRUE.equals(value) ? (checked == null ? "Y" : checked) : (unchecked == null ? "N" : unchecked);
	}

	private String fieldAttribute(Map<String, Object> config, String key) {
		String json = EntityFieldRules.asString(config.get("attributeJson"));
		if (json == null) {
			return null;
		}
		try {
			JsonNode node = objectMapper.readTree(json).get(key);
			return node == null || node.isNull() ? null : node.asText();
		} catch (JsonProcessingException ex) {
			return null;
		}
	}

	private Object convertNumber(String label, Object raw, Integer maxLength) {
		String text = String.valueOf(raw).trim();
		if (maxLength != null && text.replace("-", "").replace(".", "").length() > maxLength) {
			throw new InvalidRequestException(label + " cannot be longer than " + maxLength + " digits.");
		}
		try {
			if (raw instanceof Number number) {
				return number;
			}
			if (text.contains(".")) {
				return new BigDecimal(text);
			}
			return Long.parseLong(text);
		} catch (NumberFormatException ex) {
			throw new InvalidRequestException(label + " must be a number.");
		}
	}

	private Object convertBoolean(String label, Object raw) {
		if (raw instanceof Boolean bool) {
			return bool;
		}
		String text = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
		return switch (text) {
			case "true", "y", "yes", "1", "t" -> true;
			case "false", "n", "no", "0", "f" -> false;
			default -> throw new InvalidRequestException(label + " must be Yes or No.");
		};
	}

	private Object convertDate(String label, Object raw, ColumnSchema column) {
		String text = String.valueOf(raw).trim();
		try {
			boolean timestamp = column.dataType() != null
					&& column.dataType().toLowerCase(Locale.ROOT).contains("timestamp");
			if (text.length() <= 10) {
				LocalDate date = LocalDate.parse(text);
				return timestamp ? Timestamp.valueOf(date.atStartOfDay()) : Date.valueOf(date);
			}
			LocalDateTime dateTime = parseDateTime(text);
			return timestamp ? Timestamp.valueOf(dateTime) : Date.valueOf(dateTime.toLocalDate());
		} catch (DateTimeParseException | IllegalArgumentException ex) {
			throw new InvalidRequestException(label + " must be a valid date.");
		}
	}

	private LocalDateTime parseDateTime(String text) {
		String normalized = text.replace(" ", "T");
		try {
			return LocalDateTime.parse(normalized);
		} catch (DateTimeParseException ignored) {
			// try offset and instant forms returned by the read API
		}
		try {
			return OffsetDateTime.parse(normalized).toLocalDateTime();
		} catch (DateTimeParseException ignored) {
			return LocalDateTime.ofInstant(Instant.parse(normalized), ZoneOffset.UTC);
		}
	}

	private Object convertString(TreatableField field, String label, Object raw, Integer maxLength) {
		String text = String.valueOf(raw);
		if (maxLength != null && text.length() > maxLength) {
			throw new InvalidRequestException(label + " cannot be longer than " + maxLength + " characters.");
		}
		return text.trim();
	}

	private Integer maxLength(TreatableField field) {
		EntityFieldRules.SizeLimit size = EntityFieldRules.parseFieldSize(field.config.get("fieldSize"));
		if (size.max() != null) {
			return size.max();
		}
		return field.schema.maxLength();
	}

	private String normalizeDataType(TreatableField field) {
		String configured = EntityFieldRules.asString(field.config.get("dataType"));
		String fieldType = EntityFieldRules.asString(field.config.get("fieldType"));
		if (fieldType != null) {
			String type = fieldType.toUpperCase(Locale.ROOT);
			if ("CHECKBOX".equals(type)) {
				return "boolean";
			}
			if ("DATE".equals(type)) {
				return "date";
			}
			if ("NUMERIC_TEXT_BOX".equals(type) || "NUMBER".equals(type)) {
				return "number";
			}
		}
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
		String dbType = field.schema.dataType() == null ? "" : field.schema.dataType().toLowerCase(Locale.ROOT);
		if (dbType.contains("bool")) {
			return "boolean";
		}
		if (dbType.contains("date") || dbType.contains("time")) {
			return "date";
		}
		if (dbType.contains("int") || dbType.contains("numeric") || dbType.contains("decimal")
				|| dbType.contains("double") || dbType.contains("real")) {
			return "number";
		}
		return "string";
	}

	private void applyInsertSystemColumns(ResolvedEntity entity, Map<String, BoundValue> values) {
		CoreUser user = currentUserService.requireCurrentUser();
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		LocalDateTime now = LocalDateTime.now();

		putIfColumnPresent(entity, values, "tenant_id", tenantId);
		putAuditUser(entity, values, "created_by", user);
		putAuditUser(entity, values, "last_updated_by", user);
		putIfColumnPresent(entity, values, "creation_date", Timestamp.valueOf(now));
		putIfColumnPresent(entity, values, "last_update_date", Timestamp.valueOf(now));
		putIfColumnPresent(entity, values, "last_updated_date", Timestamp.valueOf(now));
	}

	private void applyUpdateSystemColumns(ResolvedEntity entity, Map<String, BoundValue> values) {
		CoreUser user = currentUserService.requireCurrentUser();
		LocalDateTime now = LocalDateTime.now();
		putAuditUser(entity, values, "last_updated_by", user);
		putIfColumnPresent(entity, values, "last_update_date", Timestamp.valueOf(now));
		putIfColumnPresent(entity, values, "last_updated_date", Timestamp.valueOf(now));
	}

	private void putAuditUser(ResolvedEntity entity, Map<String, BoundValue> values, String column, CoreUser user) {
		if (!entity.schema.hasColumn(column) || values.containsKey(column) || isTreatableColumn(entity, column)) {
			return;
		}
		ColumnSchema schema = entity.schema.column(column);
		String dbType = schema.dataType() == null ? "" : schema.dataType().toLowerCase(Locale.ROOT);
		if (dbType.contains("char") || dbType.contains("text")) {
			values.put(column, new BoundValue(user.getUsername()));
		} else {
			values.put(column, new BoundValue(user.getUserId()));
		}
	}

	private void putIfColumnPresent(ResolvedEntity entity, Map<String, BoundValue> values, String column, Object value) {
		if (!entity.schema.hasColumn(column) || values.containsKey(column) || isTreatableColumn(entity, column)) {
			return;
		}
		values.put(column, new BoundValue(value));
	}

	private boolean isTreatableColumn(ResolvedEntity entity, String column) {
		return entity.treatable.stream().anyMatch(field -> field.column.equals(column));
	}

	private String selectClause(ResolvedEntity entity) {
		List<String> columns = new ArrayList<>();
		columns.add(entity.schema.idColumn());
		for (TreatableField field : entity.treatable) {
			if (!columns.contains(field.column) && !EntityFieldRules.isSecret(field.config)) {
				columns.add(field.column);
			}
		}
		return joinQuoted(columns);
	}

	private Map<String, Object> mapRow(ResolvedEntity entity, java.sql.ResultSet rs) throws java.sql.SQLException {
		Map<String, Object> row = new LinkedHashMap<>();
		String idColumn = entity.schema.idColumn();
		Object idValue = rs.getObject(idColumn);
		row.put(idJavaName(entity), idValue);
		row.put("id", idValue);
		for (TreatableField field : entity.treatable) {
			if (EntityFieldRules.isSecret(field.config)) {
				continue;
			}
			String javaName = EntityFieldRules.asString(field.config.get("javaName"));
			if (javaName == null) {
				javaName = field.column;
			}
			row.put(javaName, rs.getObject(field.column));
		}
		return row;
	}

	private List<String> requestedFields(ResolvedEntity entity, String fields) {
		List<String> requested = responseFieldFilter.parse(fields);
		if (requested.isEmpty()) {
			return requested;
		}
		responseFieldFilter.validateKnown(requested, knownFieldNames(entity));
		return requested;
	}

	private Map<String, Object> projectRow(ResolvedEntity entity, Map<String, Object> row, List<String> requested) {
		if (requested == null || requested.isEmpty()) {
			return row;
		}
		Map<String, Object> projected = responseFieldFilter.project(row, requested);
		projected.entrySet().removeIf(entry -> !isReturnableResponseKey(entity, entry.getKey()));
		return projected;
	}

	private boolean isReturnableResponseKey(ResolvedEntity entity, String key) {
		if (key == null || EntityFieldRules.isSecretName(key)) {
			return false;
		}
		if ("id".equalsIgnoreCase(key)) {
			return true;
		}
		for (Map<String, Object> field : entity.fields) {
			String javaName = EntityFieldRules.asString(field.get("javaName"));
			if (javaName != null && javaName.equalsIgnoreCase(key)) {
				return EntityFieldRules.isTreatable(field) && !EntityFieldRules.isSecret(field);
			}
		}
		return true;
	}

	private Set<String> knownFieldNames(ResolvedEntity entity) {
		Set<String> names = new LinkedHashSet<>();
		names.add("id");
		names.add(idJavaName(entity));
		for (Map<String, Object> field : entity.fields) {
			String javaName = EntityFieldRules.asString(field.get("javaName"));
			if (javaName != null) {
				names.add(javaName);
			}
		}
		return names;
	}

	private String idJavaName(ResolvedEntity entity) {
		String idColumn = entity.schema.idColumn();
		for (Map<String, Object> field : entity.fields) {
			String dbName = EntityFieldRules.asString(field.get("dbName"));
			if (dbName != null && idColumn.equalsIgnoreCase(dbName)) {
				String javaName = EntityFieldRules.asString(field.get("javaName"));
				if (javaName != null) {
					return javaName;
				}
			}
		}
		return "id";
	}

	private boolean appendFilter(
			ResolvedEntity entity,
			StringBuilder sql,
			List<Object> args,
			String filterField,
			String filterValue) {
		boolean hasField = StringUtils.hasText(filterField);
		boolean hasValue = StringUtils.hasText(filterValue);
		if (!hasField && !hasValue) {
			return false;
		}
		if (!hasField || !hasValue) {
			throw new InvalidRequestException("Please choose a filter field and value.");
		}
		String column = filterColumn(entity, filterField.trim());
		sql.append(" WHERE ").append(TableSchemaService.quote(column)).append(" = ?");
		args.add(convertFilterValue(entity, column, filterValue.trim()));
		return true;
	}

	private boolean appendSearch(
			ResolvedEntity entity,
			StringBuilder sql,
			List<Object> args,
			String search,
			boolean alreadyHasWhere) {
		if (!StringUtils.hasText(search)) {
			return false;
		}
		List<String> columns = new ArrayList<>();
		for (TreatableField field : entity.treatable) {
			if (EntityFieldRules.isSecret(field.config) || columns.contains(field.column)) {
				continue;
			}
			String dbType = field.schema == null || field.schema.dataType() == null
					? ""
					: field.schema.dataType().toLowerCase(Locale.ROOT);
			if (dbType.contains("char") || dbType.contains("text")) {
				columns.add(field.column);
			}
		}
		if (columns.isEmpty()) {
			return false;
		}
		String pattern = "%" + search.trim()
				.replace("\\", "\\\\")
				.replace("%", "\\%")
				.replace("_", "\\_") + "%";
		sql.append(alreadyHasWhere ? " AND (" : " WHERE (");
		for (int i = 0; i < columns.size(); i++) {
			if (i > 0) {
				sql.append(" OR ");
			}
			sql.append(TableSchemaService.quote(columns.get(i))).append(" ILIKE ?");
			args.add(pattern);
		}
		sql.append(")");
		return true;
	}

	private String filterColumn(ResolvedEntity entity, String filterField) {
		for (Map<String, Object> field : entity.fields) {
			String javaName = EntityFieldRules.asString(field.get("javaName"));
			String dbName = EntityFieldRules.asString(field.get("dbName"));
			if ((javaName != null && javaName.equalsIgnoreCase(filterField))
					|| (dbName != null && dbName.equalsIgnoreCase(filterField))) {
				if (dbName == null) {
					break;
				}
				String column = TableSchemaService.requireIdentifier(dbName, "column");
				if (entity.schema.hasColumn(column)) {
					return column;
				}
			}
		}
		if ("id".equalsIgnoreCase(filterField) || filterField.equalsIgnoreCase(idJavaName(entity))) {
			return entity.schema.idColumn();
		}
		throw new InvalidRequestException("The field '" + filterField + "' is not available.");
	}

	private Object convertFilterValue(ResolvedEntity entity, String column, String filterValue) {
		ColumnSchema schema = entity.schema.column(column);
		String dbType = schema == null || schema.dataType() == null ? "" : schema.dataType().toLowerCase(Locale.ROOT);
		if (dbType.contains("int") || dbType.contains("numeric") || dbType.contains("decimal")) {
			try {
				if (filterValue.contains(".")) {
					return new BigDecimal(filterValue);
				}
				return Long.parseLong(filterValue);
			} catch (NumberFormatException ex) {
				throw new InvalidRequestException("Please select a valid record and try again.");
			}
		}
		return filterValue;
	}

	private String tenantWhere(ResolvedEntity entity, List<Object> args, boolean alreadyHasWhere) {
		if (!entity.schema.hasColumn("tenant_id")) {
			return "";
		}
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		args.add(tenantId);
		return (alreadyHasWhere ? " AND " : " WHERE ") + TableSchemaService.quote("tenant_id") + " = ?";
	}

	private void appendTenantAnd(ResolvedEntity entity, StringBuilder sql, List<Object> args) {
		if (!entity.schema.hasColumn("tenant_id")) {
			return;
		}
		sql.append(" AND ").append(TableSchemaService.quote("tenant_id")).append(" = ?");
		args.add(roleAccessService.resolveTenantIdForCurrentUser());
	}

	private Object convertId(ResolvedEntity entity, String id) {
		if (!StringUtils.hasText(id)) {
			throw new InvalidRequestException("Please select a record and try again.");
		}
		ColumnSchema column = entity.schema.column(entity.schema.idColumn());
		String dbType = column == null || column.dataType() == null ? "" : column.dataType().toLowerCase(Locale.ROOT);
		if (dbType.contains("int") || dbType.contains("numeric")) {
			try {
				return Long.parseLong(id.trim());
			} catch (NumberFormatException ex) {
				throw new InvalidRequestException("Please select a valid record and try again.");
			}
		}
		return id.trim();
	}

	private boolean containsKey(Map<String, Object> request, TreatableField field) {
		String javaName = EntityFieldRules.asString(field.config.get("javaName"));
		return (javaName != null && request.containsKey(javaName)) || request.containsKey(field.column);
	}

	private Object lookupValue(Map<String, Object> request, TreatableField field) {
		String javaName = EntityFieldRules.asString(field.config.get("javaName"));
		if (javaName != null && request.containsKey(javaName)) {
			return request.get(javaName);
		}
		return request.get(field.column);
	}

	private static String label(TreatableField field) {
		String prompt = EntityFieldRules.asString(field.config.get("prompt"));
		if (prompt != null) {
			return prompt;
		}
		String javaName = EntityFieldRules.asString(field.config.get("javaName"));
		return javaName == null ? field.column : javaName;
	}

	private static String joinQuoted(List<String> columns) {
		List<String> quoted = new ArrayList<>();
		for (String column : columns) {
			quoted.add(TableSchemaService.quote(column));
		}
		return String.join(", ", quoted);
	}

	private static String placeholders(int count) {
		return String.join(", ", java.util.Collections.nCopies(count, "?"));
	}

	private record TreatableField(Map<String, Object> config, String column, ColumnSchema schema) {
	}

	private record BoundValue(Object jdbcValue) {
	}

	private record ResolvedEntity(
			Map<String, Object> config,
			TableSchema schema,
			List<Map<String, Object>> fields,
			List<TreatableField> treatable) {
	}
}
