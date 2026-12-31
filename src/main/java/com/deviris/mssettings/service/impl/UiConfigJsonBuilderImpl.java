package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.UiConfig;
import com.deviris.mssettings.entity.UiConfigDetail;
import com.deviris.mssettings.entity.UiConfigEntity;
import com.deviris.mssettings.repository.UiConfigDetailRepository;
import com.deviris.mssettings.repository.UiConfigEntityRepository;
import com.deviris.mssettings.repository.UiConfigRepository;
import com.deviris.mssettings.service.EntityFieldRules;
import com.deviris.mssettings.service.UiConfigJsonBuilder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class UiConfigJsonBuilderImpl implements UiConfigJsonBuilder {

	private final UiConfigRepository uiConfigRepository;
	private final UiConfigEntityRepository uiConfigEntityRepository;
	private final UiConfigDetailRepository uiConfigDetailRepository;

	public UiConfigJsonBuilderImpl(
			UiConfigRepository uiConfigRepository,
			UiConfigEntityRepository uiConfigEntityRepository,
			UiConfigDetailRepository uiConfigDetailRepository) {
		this.uiConfigRepository = uiConfigRepository;
		this.uiConfigEntityRepository = uiConfigEntityRepository;
		this.uiConfigDetailRepository = uiConfigDetailRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public List<Map<String, Object>> buildAllEntities() {
		Set<Long> configIds = uiConfigRepository.findAll().stream()
				.map(UiConfig::getConfigId)
				.collect(Collectors.toSet());

		List<UiConfigEntity> entities = uiConfigEntityRepository.findAllByOrderBySeqNoAscConfigEntityIdAsc()
				.stream()
				.filter(entity -> entity.getConfigId() == null || configIds.isEmpty()
						|| configIds.contains(entity.getConfigId()))
				.toList();

		if (entities.isEmpty()) {
			return List.of();
		}

		List<Long> entityIds = entities.stream().map(UiConfigEntity::getConfigEntityId).toList();
		Map<Long, List<UiConfigDetail>> detailsByEntity = uiConfigDetailRepository.findByConfigEntityIdIn(entityIds)
				.stream()
				.collect(Collectors.groupingBy(UiConfigDetail::getConfigEntityId, LinkedHashMap::new, Collectors.toList()));

		List<Map<String, Object>> result = new ArrayList<>();
		for (UiConfigEntity entity : entities) {
			result.add(toEntityJson(entity, detailsByEntity.getOrDefault(entity.getConfigEntityId(), List.of())));
		}
		return result;
	}

	private Map<String, Object> toEntityJson(UiConfigEntity entity, List<UiConfigDetail> details) {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("configEntityId", entity.getConfigEntityId());
		json.put("configId", entity.getConfigId());
		json.put("name", trimToNull(entity.getName()));
		json.put("entityName", firstNonBlank(entity.getEntityName(), entity.getName()));
		json.put("seqNo", entity.getSeqNo());
		json.put("configType", trimToNull(entity.getConfigType()));
		json.put("parentEntity", trimToNull(entity.getParentEntity()));
		json.put("prompt", firstNonBlank(entity.getName(), entity.getEntityName()));
		json.put("visible", "Y");
		json.put("attributeJson", trimToNull(entity.getAttributeJson()));
		json.put("tabs", buildTabs(details));
		return json;
	}

	private List<Map<String, Object>> buildTabs(List<UiConfigDetail> details) {
		Map<String, TabBucket> tabs = new LinkedHashMap<>();

		List<UiConfigDetail> tabRows = details.stream()
				.filter(this::isTabRow)
				.sorted(detailOrder())
				.toList();
		for (UiConfigDetail tabRow : tabRows) {
			String tabName = firstNonBlank(tabRow.getTabName(), tabRow.getPrompt(), tabRow.getDefaultPrompt(), "default");
			TabBucket bucket = tabs.computeIfAbsent(tabName, TabBucket::new);
			bucket.prompt = firstNonBlank(tabRow.getPrompt(), tabRow.getDefaultPrompt(), tabName);
			bucket.tabSeqNo = firstNonBlank(tabRow.getTabSeqNo(), bucket.tabSeqNo, "1");
			bucket.visible = firstNonBlank(trimFlag(tabRow.getVisible()), "Y");
			bucket.attributeJson = firstNonBlank(trimToNull(tabRow.getAttributeJson()), bucket.attributeJson);
		}

		List<UiConfigDetail> fieldRows = details.stream()
				.filter(detail -> !isTabRow(detail))
				.sorted(detailOrder())
				.toList();
		for (UiConfigDetail field : fieldRows) {
			String tabName = firstNonBlank(field.getTabName(), "default");
			TabBucket bucket = tabs.computeIfAbsent(tabName, TabBucket::new);
			if (bucket.prompt == null) {
				bucket.prompt = tabName;
			}
			if (bucket.tabSeqNo == null) {
				bucket.tabSeqNo = firstNonBlank(field.getTabSeqNo(), "1");
			}
			if (bucket.visible == null) {
				bucket.visible = "Y";
			}
			bucket.fields.add(toFieldJson(field));
		}

		return tabs.values().stream()
				.sorted(Comparator
						.comparing((TabBucket tab) -> parseSeq(tab.tabSeqNo))
						.thenComparing(tab -> tab.tabName, String.CASE_INSENSITIVE_ORDER))
				.map(TabBucket::toJson)
				.toList();
	}

	private Map<String, Object> toFieldJson(UiConfigDetail field) {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("configDetailsId", field.getConfigDetailsId());
		json.put("javaName", trimToNull(field.getJavaName()));
		json.put("dbName", trimToNull(field.getDbName()));
		json.put("prompt", firstNonBlank(field.getPrompt(), field.getDefaultPrompt(), field.getJavaName()));
		json.put("dataType", mapDataType(field.getDataType()));
		json.put("fieldType", mapFieldType(field.getFieldType(), field.getJavaName(), field.getDataType()));
		json.put("fieldPosition", firstNonBlank(field.getFieldPosition(), "LFT"));
		json.put("fieldSeqNo", firstNonBlank(field.getFieldSeqNo(),
				field.getSeqNo() == null ? null : String.valueOf(field.getSeqNo())));
		json.put("visible", firstNonBlank(trimFlag(field.getVisible()), "Y"));
		json.put("required", firstNonBlank(trimFlag(field.getRequired()), trimFlag(field.getIsMandatory())));
		json.put("isMandatory", trimFlag(field.getIsMandatory()));
		json.put("systemRestrict", trimFlag(field.getSystemRestrict()));
		json.put("fieldSize", trimToNull(field.getFieldSize()));
		json.put("entityName", trimToNull(field.getEntityName()));
		json.put("lovType", trimToNull(field.getLovType()));
		json.put("lovApi", trimToNull(field.getLovApi()));
		json.put("lovKey", trimToNull(field.getLovKey()));
		json.put("lovValue", trimToNull(field.getLovValue()));
		json.put("dependentOn", trimToNull(field.getDependentOn()));
		json.put("attributeJson", trimToNull(field.getAttributeJson()));
		json.put("defaultValue", EntityFieldRules.defaultValue(json));
		json.put("disabled", EntityFieldRules.isReadOnly(json) ? "Y" : "N");
		return json;
	}

	private boolean isTabRow(UiConfigDetail detail) {
		if (detail.getObjType() != null && "TAB".equalsIgnoreCase(detail.getObjType().trim())) {
			return true;
		}
		return !StringUtils.hasText(detail.getJavaName()) && StringUtils.hasText(detail.getTabName())
				&& !StringUtils.hasText(detail.getFieldType());
	}

	private static Comparator<UiConfigDetail> detailOrder() {
		return Comparator
				.comparing((UiConfigDetail detail) -> parseSeq(detail.getTabSeqNo()))
				.thenComparing(detail -> parseSeq(firstNonBlank(detail.getFieldSeqNo(),
						detail.getSeqNo() == null ? null : String.valueOf(detail.getSeqNo()))))
				.thenComparing(UiConfigDetail::getConfigDetailsId, Comparator.nullsLast(Long::compareTo));
	}

	static String mapFieldType(String fieldType, String javaName) {
		return mapFieldType(fieldType, javaName, null);
	}

	static String mapFieldType(String fieldType, String javaName, String dataType) {
		String type = fieldType == null ? "" : fieldType.trim().toUpperCase(Locale.ROOT);
		String name = javaName == null ? "" : javaName.toLowerCase(Locale.ROOT);
		if ("PASSWORD".equals(type) || name.contains("password")) {
			return "PASSWORD";
		}
		if ("EMAIL".equals(type) || name.contains("email")) {
			return "EMAIL";
		}
		if ("PHONE".equals(type) || "MOBILE".equals(type) || "TEL".equals(type)
				|| name.contains("phone") || name.contains("mobile")) {
			return "PHONE";
		}
		if ("HIDDEN".equals(type)) {
			return "HIDDEN";
		}
		if (isBooleanDataType(dataType) || "CHECKBOX".equals(type) || "BOOLEAN".equals(type)) {
			return "CHECKBOX";
		}
		return switch (type) {
			case "TEXT", "TEXT_BOX" -> "TEXT_BOX";
			case "NUMBER", "NUMERIC_TEXT_BOX" -> "NUMERIC_TEXT_BOX";
			case "DATE" -> "DATE";
			case "TEXT_AREA", "TEXTAREA" -> "TEXT_AREA";
			case "EMAIL" -> "EMAIL";
			case "PHONE", "MOBILE", "TEL" -> "PHONE";
			case "" -> "TEXT_BOX";
			default -> type;
		};
	}

	static String mapDataType(String dataType) {
		if (!StringUtils.hasText(dataType)) {
			return null;
		}
		return switch (dataType.trim().toUpperCase(Locale.ROOT)) {
			case "NUMBER", "NUMERIC", "INTEGER", "LONG", "DECIMAL" -> "number";
			case "DATE", "DATETIME", "TIMESTAMP" -> "date";
			case "BOOLEAN", "BOOL", "BIT" -> "boolean";
			case "VARCHAR", "TEXT", "STRING", "CHAR" -> "string";
			default -> dataType.trim().toLowerCase(Locale.ROOT);
		};
	}

	private static boolean isBooleanDataType(String dataType) {
		if (!StringUtils.hasText(dataType)) {
			return false;
		}
		String type = dataType.trim().toUpperCase(Locale.ROOT);
		return "BOOLEAN".equals(type) || "BOOL".equals(type) || "BIT".equals(type);
	}

	private static long parseSeq(String value) {
		if (!StringUtils.hasText(value)) {
			return Long.MAX_VALUE;
		}
		try {
			return Long.parseLong(value.trim());
		} catch (NumberFormatException ex) {
			return Long.MAX_VALUE;
		}
	}

	private static String trimFlag(String value) {
		String trimmed = trimToNull(value);
		return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
	}

	private static String trimToNull(String value) {
		if (!StringUtils.hasText(value)) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	private static String firstNonBlank(String... values) {
		if (values == null) {
			return null;
		}
		for (String value : values) {
			String trimmed = trimToNull(value);
			if (trimmed != null) {
				return trimmed;
			}
		}
		return null;
	}

	private static final class TabBucket {
		private final String tabName;
		private String prompt;
		private String tabSeqNo;
		private String visible;
		private String attributeJson;
		private final List<Map<String, Object>> fields = new ArrayList<>();

		private TabBucket(String tabName) {
			this.tabName = tabName;
		}

		private Map<String, Object> toJson() {
			fields.sort(Comparator
					.comparing((Map<String, Object> field) -> parseSeq(asString(field.get("fieldSeqNo"))))
					.thenComparing(field -> asLong(field.get("configDetailsId")), Comparator.nullsLast(Long::compareTo)));
			Map<String, Object> json = new LinkedHashMap<>();
			json.put("tabName", tabName);
			json.put("prompt", prompt);
			json.put("tabSeqNo", tabSeqNo);
			json.put("visible", visible == null ? "Y" : visible);
			if (attributeJson != null) {
				json.put("attributeJson", attributeJson);
			}
			json.put("fields", fields);
			return json;
		}

		private static String asString(Object value) {
			return value == null ? null : value.toString();
		}

		private static Long asLong(Object value) {
			if (value instanceof Number number) {
				return number.longValue();
			}
			return null;
		}
	}
}
