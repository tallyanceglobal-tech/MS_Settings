package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class TableSchemaService {

	private static final Pattern IDENTIFIER = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");

	private final JdbcTemplate jdbcTemplate;

	public TableSchemaService(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public boolean tableExists(String tableName) {
		String table = requireIdentifier(tableName, "table");
		Integer count = jdbcTemplate.queryForObject(
				"""
				SELECT COUNT(*) FROM information_schema.tables
				WHERE table_schema = current_schema() AND table_name = ?
				""",
				Integer.class,
				table);
		return count != null && count > 0;
	}

	public List<String> findTablesContainingColumns(List<String> requiredColumns) {
		if (requiredColumns == null || requiredColumns.isEmpty()) {
			return List.of();
		}
		List<String> columns = requiredColumns.stream()
				.filter(StringUtils::hasText)
				.map(column -> requireIdentifier(column, "column"))
				.distinct()
				.toList();
		if (columns.isEmpty()) {
			return List.of();
		}

		String placeholders = String.join(", ", java.util.Collections.nCopies(columns.size(), "?"));
		List<Object> args = new ArrayList<>(columns);
		args.add(columns.size());
		return jdbcTemplate.query(
				"""
				SELECT c.table_name
				FROM information_schema.columns c
				JOIN information_schema.tables t
				  ON t.table_schema = c.table_schema AND t.table_name = c.table_name
				WHERE c.table_schema = current_schema()
				  AND t.table_type = 'BASE TABLE'
				  AND c.table_name NOT LIKE 'ui_config%%'
				  AND c.column_name IN (%s)
				GROUP BY c.table_name
				HAVING COUNT(DISTINCT c.column_name) = ?
				ORDER BY c.table_name
				""".formatted(placeholders),
				(rs, rowNum) -> rs.getString(1).toLowerCase(Locale.ROOT),
				args.toArray());
	}

	public TableSchema load(String tableName) {
		String table = requireIdentifier(tableName, "table");
		if (!tableExists(table)) {
			throw new InvalidRequestException("Configured table was not found: " + table);
		}

		List<Map<String, Object>> rows = jdbcTemplate.queryForList(
				"""
				SELECT column_name, data_type, is_nullable, column_default, is_identity,
				       character_maximum_length
				FROM information_schema.columns
				WHERE table_schema = current_schema() AND table_name = ?
				ORDER BY ordinal_position
				""",
				table);

		Map<String, ColumnSchema> columns = new LinkedHashMap<>();
		for (Map<String, Object> row : rows) {
			String name = String.valueOf(row.get("column_name")).toLowerCase(Locale.ROOT);
			columns.put(name, new ColumnSchema(
					name,
					String.valueOf(row.get("data_type")),
					"YES".equalsIgnoreCase(String.valueOf(row.get("is_nullable"))),
					row.get("column_default") == null ? null : String.valueOf(row.get("column_default")),
					"YES".equalsIgnoreCase(String.valueOf(row.get("is_identity"))),
					asInteger(row.get("character_maximum_length"))));
		}

		List<String> primaryKeys = jdbcTemplate.query(
				"""
				SELECT kcu.column_name
				FROM information_schema.table_constraints tc
				JOIN information_schema.key_column_usage kcu
				  ON tc.constraint_name = kcu.constraint_name
				 AND tc.table_schema = kcu.table_schema
				WHERE tc.table_schema = current_schema()
				  AND tc.table_name = ?
				  AND tc.constraint_type = 'PRIMARY KEY'
				ORDER BY kcu.ordinal_position
				""",
				(rs, rowNum) -> rs.getString(1).toLowerCase(Locale.ROOT),
				table);

		return new TableSchema(table, columns, primaryKeys);
	}

	public static String requireIdentifier(String value, String kind) {
		if (!StringUtils.hasText(value) || !IDENTIFIER.matcher(value.trim()).matches()) {
			throw new InvalidRequestException("Invalid " + kind + " identifier");
		}
		return value.trim().toLowerCase(Locale.ROOT);
	}

	public static String quote(String identifier) {
		return "\"" + requireIdentifier(identifier, "SQL") + "\"";
	}

	private static Integer asInteger(Object value) {
		if (value instanceof Number number) {
			return number.intValue();
		}
		return null;
	}

	public record ColumnSchema(
			String name,
			String dataType,
			boolean nullable,
			String defaultValue,
			boolean identity,
			Integer maxLength) {
	}

	public record TableSchema(
			String tableName,
			Map<String, ColumnSchema> columns,
			List<String> primaryKeys) {

		public boolean hasColumn(String column) {
			return column != null && columns.containsKey(column.toLowerCase(Locale.ROOT));
		}

		public ColumnSchema column(String column) {
			return column == null ? null : columns.get(column.toLowerCase(Locale.ROOT));
		}

		public String idColumn() {
			for (ColumnSchema column : columns.values()) {
				if (column.identity()) {
					return column.name();
				}
			}
			if (!primaryKeys.isEmpty()) {
				return primaryKeys.get(0);
			}
			if (columns.containsKey("id")) {
				return "id";
			}
			throw new InvalidRequestException("No identity or primary key column found for " + tableName);
		}

		public Set<String> columnNames() {
			return new LinkedHashSet<>(columns.keySet());
		}

		public List<String> primaryKeyColumns() {
			return new ArrayList<>(primaryKeys);
		}
	}
}
