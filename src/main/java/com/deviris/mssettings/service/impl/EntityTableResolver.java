package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.UiConfigDetail;
import com.deviris.mssettings.entity.UiConfigEntity;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.repository.UiConfigDetailRepository;
import com.deviris.mssettings.repository.UiConfigEntityRepository;
import com.deviris.mssettings.service.EntityFieldRules;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Resolves the physical table for any ui_config entity from config + DB catalog.
 * No per-entity table names are hardcoded.
 */
@Service
public class EntityTableResolver {

	private final UiConfigEntityRepository uiConfigEntityRepository;
	private final UiConfigDetailRepository uiConfigDetailRepository;
	private final TableSchemaService tableSchemaService;
	private final ObjectMapper objectMapper;

	public EntityTableResolver(
			UiConfigEntityRepository uiConfigEntityRepository,
			UiConfigDetailRepository uiConfigDetailRepository,
			TableSchemaService tableSchemaService,
			ObjectMapper objectMapper) {
		this.uiConfigEntityRepository = uiConfigEntityRepository;
		this.uiConfigDetailRepository = uiConfigDetailRepository;
		this.tableSchemaService = tableSchemaService;
		this.objectMapper = objectMapper;
	}

	public String resolveTable(Map<String, Object> entityConfig) {
		Long entityId = asLong(entityConfig.get("configEntityId"));
		UiConfigEntity entity = entityId == null ? null : uiConfigEntityRepository.findById(entityId).orElse(null);

		String declared = firstExistingTable(
				tableFromAttributeJson(EntityFieldRules.asString(entityConfig.get("attributeJson"))),
				entity == null ? null : tableFromAttributeJson(entity.getAttributeJson()),
				EntityFieldRules.asString(entityConfig.get("tableName")));
		if (declared != null) {
			return declared;
		}

		Set<String> nameCandidates = new LinkedHashSet<>();
		List<UiConfigDetail> details = entityId == null
				? List.of()
				: uiConfigDetailRepository.findByConfigEntityId(entityId);
		for (UiConfigDetail detail : details) {
			addCandidate(nameCandidates, detail.getEntityName());
		}
		addCandidate(nameCandidates, EntityFieldRules.asString(entityConfig.get("entityName")));
		if (entity != null) {
			addCandidate(nameCandidates, entity.getEntityName());
		}
		for (String candidate : nameCandidates) {
			if (tableSchemaService.tableExists(candidate)) {
				return TableSchemaService.requireIdentifier(candidate, "table");
			}
		}

		List<String> configuredColumns = configuredDbNames(entityConfig, details);
		List<String> matches = tableSchemaService.findTablesContainingColumns(configuredColumns);
		if (matches.size() == 1) {
			return matches.get(0);
		}
		if (matches.size() > 1) {
			throw new InvalidRequestException(
					"Multiple tables match this entity's configured columns. Set attribute_json.tableName.");
		}

		throw new InvalidRequestException(
				"No physical table mapping found. Set ui_config_entity.attribute_json to {\"tableName\":\"...\"}.");
	}

	private String firstExistingTable(String... names) {
		if (names == null) {
			return null;
		}
		for (String name : names) {
			if (!StringUtils.hasText(name)) {
				continue;
			}
			String candidate = name.trim();
			if (candidate.matches("^[A-Za-z_][A-Za-z0-9_]*$") && tableSchemaService.tableExists(candidate)) {
				return TableSchemaService.requireIdentifier(candidate, "table");
			}
		}
		return null;
	}

	private List<String> configuredDbNames(Map<String, Object> entityConfig, List<UiConfigDetail> details) {
		Set<String> columns = new LinkedHashSet<>();
		for (UiConfigDetail detail : details) {
			addCandidate(columns, detail.getDbName());
		}
		Object tabsObj = entityConfig.get("tabs");
		if (tabsObj instanceof List<?> tabs) {
			for (Object tabObj : tabs) {
				if (!(tabObj instanceof Map<?, ?> tab)) {
					continue;
				}
				Object fieldsObj = tab.get("fields");
				if (!(fieldsObj instanceof List<?> fields)) {
					continue;
				}
				for (Object fieldObj : fields) {
					if (fieldObj instanceof Map<?, ?> field) {
						addCandidate(columns, EntityFieldRules.asString(field.get("dbName")));
					}
				}
			}
		}
		return new ArrayList<>(columns);
	}

	private String tableFromAttributeJson(String attributeJson) {
		if (!StringUtils.hasText(attributeJson)) {
			return null;
		}
		try {
			JsonNode root = objectMapper.readTree(attributeJson);
			if (root == null || !root.isObject()) {
				return null;
			}
			for (String key : List.of("tableName", "table", "physicalTable", "dbTable")) {
				if (root.hasNonNull(key) && StringUtils.hasText(root.get(key).asText())) {
					return root.get(key).asText();
				}
			}
		} catch (Exception ignored) {
			return null;
		}
		return null;
	}

	private void addCandidate(Set<String> candidates, String value) {
		if (!StringUtils.hasText(value)) {
			return;
		}
		String trimmed = value.trim();
		if (trimmed.matches("^[A-Za-z_][A-Za-z0-9_]*$")) {
			candidates.add(trimmed.toLowerCase(Locale.ROOT));
		}
	}

	private static Long asLong(Object value) {
		if (value instanceof Number number) {
			return number.longValue();
		}
		if (value == null) {
			return null;
		}
		try {
			return Long.parseLong(value.toString());
		} catch (NumberFormatException ex) {
			return null;
		}
	}
}
