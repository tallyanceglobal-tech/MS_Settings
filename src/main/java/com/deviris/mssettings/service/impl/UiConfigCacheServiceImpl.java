package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.config.UiConfigRedisProperties;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.service.UiConfigCacheService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Service
public class UiConfigCacheServiceImpl implements UiConfigCacheService {

	public static final String ALL_ENTITIES_KEY = "ui-config:all";

	private static final Logger log = LoggerFactory.getLogger(UiConfigCacheServiceImpl.class);

	@Autowired
	private StringRedisTemplate redisTemplate;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private UiConfigRedisProperties uiConfigRedisProperties;

	@Override
	public Object getUiConfig(Long entityId, String entityName) {
		List<Map<String, Object>> all = readAllFromRedis();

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
	public boolean loadFromClasspath(boolean overwrite) {
		Boolean exists = redisTemplate.hasKey(ALL_ENTITIES_KEY);
		if (Boolean.TRUE.equals(exists) && !overwrite) {
			log.info("Redis key {} already present; skip classpath load", ALL_ENTITIES_KEY);
			return false;
		}

		String resourcePath = uiConfigRedisProperties.getClasspathResource();
		ClassPathResource resource = new ClassPathResource(resourcePath);
		if (!resource.exists()) {
			throw new IllegalStateException("Classpath ui-config resource not found: " + resourcePath);
		}

		try (InputStream in = resource.getInputStream()) {
			String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			validateUiConfigJson(json);
			redisTemplate.opsForValue().set(ALL_ENTITIES_KEY, json);
			log.info("Loaded Redis key {} from classpath {} ({} chars)", ALL_ENTITIES_KEY, resourcePath, json.length());
			return true;
		} catch (IllegalStateException ex) {
			throw ex;
		} catch (Exception ex) {
			throw new IllegalStateException("Failed to load ui-config JSON into Redis from " + resourcePath, ex);
		}
	}

	private void validateUiConfigJson(String json) throws Exception {
		JsonNode root = objectMapper.readTree(json);
		if (root.isArray()) {
			return;
		}
		if (root.isObject() && root.has("entities") && root.get("entities").isArray()) {
			return;
		}
		throw new IllegalStateException(
				"ui-config JSON must be a JSON array or an object with an entities array");
	}

	private static boolean matches(Map<String, Object> entity, Long entityId, String entityName,
			boolean hasId, boolean hasName) {
		boolean idOk = !hasId || entityId.equals(asLong(entity.get("configEntityId")));
		boolean nameOk = !hasName || entityName.equalsIgnoreCase(asString(entity.get("entityName")));
		return idOk && nameOk;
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

	private List<Map<String, Object>> readAllFromRedis() {
		String json = redisTemplate.opsForValue().get(ALL_ENTITIES_KEY);
		if (json == null || json.isBlank()) {
			throw new ResourceNotFoundException(
					"Redis key not found: " + ALL_ENTITIES_KEY
							+ ". Ensure Redis is up and ui-config auto-load ran, or POST /api/internal/v1/ui-config/reload.");
		}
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
