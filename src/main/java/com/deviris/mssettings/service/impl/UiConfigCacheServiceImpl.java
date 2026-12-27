package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.service.UiConfigCacheService;
import com.deviris.mssettings.service.UiConfigJsonBuilder;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

@Service
public class UiConfigCacheServiceImpl implements UiConfigCacheService {

	public static final String ALL_ENTITIES_KEY = "ui-config:all";

	private static final Logger log = LoggerFactory.getLogger(UiConfigCacheServiceImpl.class);

	private final StringRedisTemplate redisTemplate;
	private final ObjectMapper objectMapper;
	private final UiConfigJsonBuilder uiConfigJsonBuilder;

	public UiConfigCacheServiceImpl(
			StringRedisTemplate redisTemplate,
			ObjectMapper objectMapper,
			UiConfigJsonBuilder uiConfigJsonBuilder) {
		this.redisTemplate = redisTemplate;
		this.objectMapper = objectMapper;
		this.uiConfigJsonBuilder = uiConfigJsonBuilder;
	}

	@Override
	public Object getUiConfig(Long entityId, String entityName) {
		List<Map<String, Object>> all = readAllFromRedisOrDatabase();

		boolean hasId = entityId != null;
		boolean hasName = StringUtils.hasText(entityName);

		if (!hasId && !hasName) {
			return all;
		}

		return all.stream()
				.filter(entity -> matches(entity, entityId, entityName, hasId, hasName))
				.findFirst()
				.orElseThrow(() -> new ResourceNotFoundException(notFoundMessage(entityId, entityName, hasId, hasName)));
	}

	@Override
	public boolean refreshFromDatabase() {
		List<Map<String, Object>> entities = uiConfigJsonBuilder.buildAllEntities();
		writeRedis(entities);
		log.info("Rebuilt Redis key {} from database ({} entities)", ALL_ENTITIES_KEY, entities.size());
		return true;
	}

	@Override
	public boolean loadFromDatabaseIfMissing() {
		Boolean exists = redisTemplate.hasKey(ALL_ENTITIES_KEY);
		if (Boolean.TRUE.equals(exists)) {
			log.info("Redis key {} already present; skip database load", ALL_ENTITIES_KEY);
			return false;
		}
		return refreshFromDatabase();
	}

	private List<Map<String, Object>> readAllFromRedisOrDatabase() {
		String json = redisTemplate.opsForValue().get(ALL_ENTITIES_KEY);
		if (json != null && !json.isBlank()) {
			log.info("UI config cache hit for {}", ALL_ENTITIES_KEY);
			return parseEntities(json);
		}

		log.info("UI config cache miss for {}; loading from database", ALL_ENTITIES_KEY);
		List<Map<String, Object>> entities = uiConfigJsonBuilder.buildAllEntities();
		writeRedis(entities);
		return entities;
	}

	private void writeRedis(List<Map<String, Object>> entities) {
		try {
			String json = objectMapper.writeValueAsString(entities);
			redisTemplate.opsForValue().set(ALL_ENTITIES_KEY, json);
		} catch (Exception ex) {
			throw new IllegalStateException("Failed to write UI config JSON to Redis key " + ALL_ENTITIES_KEY, ex);
		}
	}

	private List<Map<String, Object>> parseEntities(String json) {
		try {
			var root = objectMapper.readTree(json);
			if (root.isArray()) {
				return objectMapper.convertValue(root, new TypeReference<List<Map<String, Object>>>() {
				});
			}
			if (root.isObject() && root.has("entities") && root.get("entities").isArray()) {
				return objectMapper.convertValue(root.get("entities"), new TypeReference<List<Map<String, Object>>>() {
				});
			}
			throw new IllegalStateException(
					"Redis key " + ALL_ENTITIES_KEY + " must be a JSON array or an object with an entities array");
		} catch (IllegalStateException ex) {
			throw ex;
		} catch (Exception ex) {
			throw new IllegalStateException("Failed to parse Redis value for key " + ALL_ENTITIES_KEY, ex);
		}
	}

	private static boolean matches(Map<String, Object> entity, Long entityId, String entityName,
			boolean hasId, boolean hasName) {
		boolean idOk = !hasId || entityId.equals(asLong(entity.get("configEntityId")));
		boolean nameOk = !hasName || nameMatches(entity, entityName);
		return idOk && nameOk;
	}

	private static boolean nameMatches(Map<String, Object> entity, String entityName) {
		return entityName.equalsIgnoreCase(asString(entity.get("entityName")))
				|| entityName.equalsIgnoreCase(asString(entity.get("name")))
				|| entityName.equalsIgnoreCase(asString(entity.get("prompt")));
	}

	private static String notFoundMessage(Long entityId, String entityName, boolean hasId, boolean hasName) {
		if (hasId && hasName) {
			return "UI config not found for entityId=" + entityId + " and entityName=" + entityName;
		}
		if (hasId) {
			return "UI config not found for entityId=" + entityId;
		}
		return "UI config not found for entityName=" + entityName;
	}

	private static Long asLong(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof Number number) {
			return number.longValue();
		}
		try {
			return Long.valueOf(value.toString());
		} catch (NumberFormatException ex) {
			throw new InvalidRequestException("Invalid configEntityId value in cache: " + value);
		}
	}

	private static String asString(Object value) {
		return value == null ? null : value.toString();
	}
}
