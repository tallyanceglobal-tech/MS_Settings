package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.DrawingEntryLayout;
import com.deviris.mssettings.repository.DrawingEntryLayoutRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class ProductionSetup {

	static final String FABRICATION = "FABRICATION";
	static final String STAGE = "STAGE";
	static final String WEIGHT = "WEIGHT";

	private static final Set<String> EDITABLE_TYPES = Set.of("int", "number", "text", "section", "date", "input");

	private final JdbcTemplate jdbcTemplate;
	private final DrawingEntryLayoutRepository layoutRepository;

	public ProductionSetup(JdbcTemplate jdbcTemplate, DrawingEntryLayoutRepository layoutRepository) {
		this.jdbcTemplate = jdbcTemplate;
		this.layoutRepository = layoutRepository;
	}

	public record ModuleSetup(
			String code,
			String name,
			String type,
			String sourceTable,
			String productionTable,
			String statusLabel,
			String qtyLogTable,
			String sectionMasterTable) {

		public boolean fabrication() {
			return FABRICATION.equalsIgnoreCase(type) && StringUtils.hasText(productionTable)
					&& StringUtils.hasText(sourceTable) && StringUtils.hasText(qtyLogTable);
		}

		public boolean stage() {
			return STAGE.equalsIgnoreCase(type) && StringUtils.hasText(productionTable) && StringUtils.hasText(sourceTable);
		}

		public boolean configured() {
			return fabrication() || stage();
		}
	}

	public record Stage(String code, String label, String column, int seq) {
	}

	public record Column(String field, String label, String type, Integer width, boolean editable, String section) {

		public Map<String, Object> toMap() {
			Map<String, Object> map = new LinkedHashMap<>();
			map.put("field", field);
			map.put("label", label);
			map.put("type", type);
			map.put("width", width);
			map.put("editable", editable);
			return map;
		}
	}

	public List<Map<String, Object>> lookupRows(String lookupType, Long tenantId) {
		List<Map<String, Object>> rows = jdbcTemplate.queryForList(
				"""
				SELECT lookup_code, meaning, attribute1, attribute2, attribute3, attribute4, attribute5, attribute6, tenant_id
				FROM core_lookup_values
				WHERE lookup_type = ?
				  AND lookup_code <> '__TYPE__'
				  AND UPPER(COALESCE(enabled_flag, 'Y')) <> 'N'
				  AND (tenant_id = ? OR tenant_id IS NULL)
				ORDER BY tenant_id NULLS FIRST
				""",
				lookupType, tenantId);
		Map<String, Map<String, Object>> byCode = new LinkedHashMap<>();
		for (Map<String, Object> row : rows) {
			byCode.put(upper(row.get("lookup_code")), row);
		}
		return new ArrayList<>(byCode.values());
	}

	public Map<String, ModuleSetup> modules(Long tenantId) {
		Map<String, ModuleSetup> modules = new LinkedHashMap<>();
		for (Map<String, Object> row : lookupRows("DATA_MODULE", tenantId)) {
			String code = upper(row.get("lookup_code"));
			modules.put(code, new ModuleSetup(
					code,
					text(row.get("meaning"), code),
					upper(row.get("attribute1")),
					identifier(row.get("attribute2")),
					identifier(row.get("attribute3")),
					text(row.get("attribute4"), null),
					identifier(row.get("attribute5")),
					identifier(row.get("attribute6"))));
		}
		return modules;
	}

	public ModuleSetup module(String code, Long tenantId) {
		if (!StringUtils.hasText(code)) {
			return null;
		}
		return modules(tenantId).get(code.trim().toUpperCase(Locale.ROOT));
	}

	public List<String> flowTargets(String fromModule, Long tenantId) {
		String from = upper(fromModule);
		return lookupRows("PRODUCTION_FLOW", tenantId).stream()
				.filter(row -> from.equals(upper(row.get("attribute1"))) && !upper(row.get("attribute2")).isEmpty())
				.sorted(Comparator.comparingInt(row -> seq(row.get("attribute3"))))
				.map(row -> upper(row.get("attribute2")))
				.distinct()
				.toList();
	}

	public boolean flowAllowed(String fromModule, String toModule, Long tenantId) {
		return flowTargets(fromModule, tenantId).contains(upper(toModule));
	}

	public List<Stage> stages(String module, Long tenantId) {
		String code = upper(module);
		return lookupRows("PRODUCTION_STAGE", tenantId).stream()
				.filter(row -> code.equals(upper(row.get("attribute1"))) && identifier(row.get("attribute2")) != null)
				.map(row -> new Stage(
						upper(row.get("lookup_code")),
						text(row.get("meaning"), upper(row.get("lookup_code"))),
						identifier(row.get("attribute2")),
						seq(row.get("attribute3"))))
				.sorted(Comparator.comparingInt(Stage::seq))
				.toList();
	}

	public String uomKind(String uom, Long tenantId) {
		String code = upper(uom);
		if (code.isEmpty()) {
			return WEIGHT;
		}
		for (Map<String, Object> row : lookupRows("UOM", tenantId)) {
			if (code.equals(upper(row.get("lookup_code")))) {
				String kind = upper(row.get("attribute1"));
				return kind.isEmpty() ? WEIGHT : kind;
			}
		}
		return WEIGHT;
	}

	public String uomMeaning(String uom, Long tenantId) {
		String code = upper(uom);
		for (Map<String, Object> row : lookupRows("UOM", tenantId)) {
			if (code.equals(upper(row.get("lookup_code")))) {
				return text(row.get("meaning"), code);
			}
		}
		return code;
	}

	public List<Column> columns(String module, String uomKind, Long tenantId, String... sections) {
		Set<String> wanted = new java.util.LinkedHashSet<>();
		for (String section : sections) {
			wanted.add(section.toUpperCase(Locale.ROOT));
		}
		List<DrawingEntryLayout> rows = DrawingEntryLayoutServiceImpl.resolveRows(
				layoutRepository.findForModule(module, tenantId), uomKind, tenantId);
		Map<String, Column> byField = new LinkedHashMap<>();
		rows.stream()
				.filter(row -> wanted.contains(upper(row.getSection())))
				.sorted(Comparator.comparingInt(row -> row.getSeqNo() == null ? Integer.MAX_VALUE : row.getSeqNo()))
				.forEach(row -> {
					String type = row.getInputType() == null ? "text" : row.getInputType().trim().toLowerCase(Locale.ROOT);
					byField.putIfAbsent(row.getFieldName().trim(), new Column(
							row.getFieldName().trim(),
							row.getLabel(),
							type,
							row.getWidthPx(),
							EDITABLE_TYPES.contains(type),
							upper(row.getSection())));
				});
		return new ArrayList<>(byField.values());
	}

	static String upper(Object value) {
		return value == null ? "" : String.valueOf(value).trim().toUpperCase(Locale.ROOT);
	}

	private static String text(Object value, String fallback) {
		if (value == null || String.valueOf(value).isBlank()) {
			return fallback;
		}
		return String.valueOf(value).trim();
	}

	private static String identifier(Object value) {
		if (value == null || String.valueOf(value).isBlank()) {
			return null;
		}
		return TableSchemaService.requireIdentifier(String.valueOf(value), "table");
	}

	private static int seq(Object value) {
		try {
			return Integer.parseInt(String.valueOf(value).trim());
		} catch (NumberFormatException ex) {
			return Integer.MAX_VALUE;
		}
	}
}
