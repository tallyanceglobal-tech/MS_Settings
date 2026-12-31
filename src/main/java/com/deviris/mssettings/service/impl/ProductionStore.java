package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.impl.TableSchemaService.ColumnSchema;
import com.deviris.mssettings.service.impl.TableSchemaService.TableSchema;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class ProductionStore {

	private static final Set<String> AUDIT_COLUMNS = Set.of(
			"tenant_id", "created_by", "creation_date", "last_updated_by", "last_update_date", "last_updating_date",
			"created_at", "updated_at", "created_date", "updated_date");

	private final JdbcTemplate jdbcTemplate;
	private final TableSchemaService tableSchemaService;

	public ProductionStore(JdbcTemplate jdbcTemplate, TableSchemaService tableSchemaService) {
		this.jdbcTemplate = jdbcTemplate;
		this.tableSchemaService = tableSchemaService;
	}

	public TableSchema schema(String table) {
		return tableSchemaService.load(table);
	}

	public static boolean isAudit(String column) {
		return AUDIT_COLUMNS.contains(column);
	}

	public Long insert(TableSchema schema, Map<String, Object> values, Long tenantId, Long userId) {
		Map<String, Object> row = new LinkedHashMap<>();
		String idColumn = schema.idColumn();
		for (Map.Entry<String, Object> entry : values.entrySet()) {
			String column = entry.getKey();
			if (column.equals(idColumn) || !schema.hasColumn(column) || isAudit(column) || entry.getValue() == null) {
				continue;
			}
			row.put(column, coerce(schema.column(column), entry.getValue()));
		}
		Timestamp now = Timestamp.valueOf(LocalDateTime.now());
		putIfPresent(schema, row, "tenant_id", tenantId);
		putIfPresent(schema, row, "created_by", userId);
		putIfPresent(schema, row, "last_updated_by", userId);
		for (String column : List.of("creation_date", "last_update_date", "created_at", "updated_at")) {
			putIfPresent(schema, row, column, now);
		}
		List<String> columns = new ArrayList<>(row.keySet());
		StringBuilder sql = new StringBuilder("INSERT INTO ").append(TableSchemaService.quote(schema.tableName())).append(" (");
		StringBuilder marks = new StringBuilder();
		for (int i = 0; i < columns.size(); i++) {
			if (i > 0) {
				sql.append(", ");
				marks.append(", ");
			}
			sql.append(TableSchemaService.quote(columns.get(i)));
			marks.append('?');
		}
		sql.append(") VALUES (").append(marks).append(") RETURNING ").append(TableSchemaService.quote(idColumn));
		Object id = jdbcTemplate.queryForObject(sql.toString(), Object.class, row.values().toArray());
		return id instanceof Number number ? number.longValue() : null;
	}

	public void update(TableSchema schema, Object id, Map<String, Object> values, Long userId) {
		Map<String, Object> row = new LinkedHashMap<>();
		for (Map.Entry<String, Object> entry : values.entrySet()) {
			String column = entry.getKey();
			if (!schema.hasColumn(column) || isAudit(column) || column.equals(schema.idColumn())) {
				continue;
			}
			row.put(column, coerce(schema.column(column), entry.getValue()));
		}
		Timestamp now = Timestamp.valueOf(LocalDateTime.now());
		putIfPresent(schema, row, "last_updated_by", userId);
		putIfPresent(schema, row, "last_update_date", now);
		putIfPresent(schema, row, "updated_at", now);
		if (row.isEmpty()) {
			return;
		}
		StringBuilder sql = new StringBuilder("UPDATE ").append(TableSchemaService.quote(schema.tableName())).append(" SET ");
		List<Object> args = new ArrayList<>();
		int i = 0;
		for (Map.Entry<String, Object> entry : row.entrySet()) {
			if (i++ > 0) {
				sql.append(", ");
			}
			sql.append(TableSchemaService.quote(entry.getKey())).append(" = ?");
			args.add(entry.getValue());
		}
		sql.append(" WHERE ").append(TableSchemaService.quote(schema.idColumn())).append(" = ?");
		args.add(id);
		jdbcTemplate.update(sql.toString(), args.toArray());
	}

	public void delete(TableSchema schema, Object id) {
		jdbcTemplate.update("DELETE FROM " + TableSchemaService.quote(schema.tableName()) + " WHERE "
				+ TableSchemaService.quote(schema.idColumn()) + " = ?", id);
	}

	private static void putIfPresent(TableSchema schema, Map<String, Object> row, String column, Object value) {
		if (value != null && schema.hasColumn(column) && !row.containsKey(column)) {
			row.put(column, value);
		}
	}

	public static Object coerce(ColumnSchema column, Object raw) {
		if (raw == null) {
			return null;
		}
		if (raw instanceof String text && text.isBlank()) {
			return null;
		}
		String type = column.dataType() == null ? "" : column.dataType().toLowerCase(Locale.ROOT);
		String text = String.valueOf(raw).trim();
		try {
			if (type.equals("numeric") || type.equals("double precision") || type.equals("real")) {
				return raw instanceof BigDecimal decimal ? decimal : new BigDecimal(text);
			}
			if (type.equals("integer") || type.equals("smallint")) {
				return new BigDecimal(text).setScale(0, java.math.RoundingMode.HALF_UP).intValueExact();
			}
			if (type.equals("bigint")) {
				return new BigDecimal(text).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
			}
			if (type.equals("date")) {
				if (raw instanceof Date date) {
					return date;
				}
				return Date.valueOf(LocalDate.parse(text.length() >= 10 ? text.substring(0, 10) : text));
			}
			if (type.startsWith("timestamp")) {
				if (raw instanceof Timestamp timestamp) {
					return timestamp;
				}
				return Timestamp.valueOf(LocalDateTime.parse(text.replace(' ', 'T')));
			}
			if (type.equals("boolean")) {
				return raw instanceof Boolean bool ? bool : Boolean.parseBoolean(text);
			}
			if (type.equals("bytea")) {
				return raw;
			}
		} catch (NumberFormatException | ArithmeticException | DateTimeParseException ex) {
			throw new InvalidRequestException("Please enter a valid value for " + ProductionFormulas.camel(column.name()) + ".");
		}
		if (column.maxLength() != null && text.length() > column.maxLength()) {
			return text.substring(0, column.maxLength());
		}
		return text;
	}
}
