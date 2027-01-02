package com.deviris.mssettings.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Component
public class ProductionCache {

	private static final Logger log = LoggerFactory.getLogger(ProductionCache.class);
	private static final Duration SECTIONS_TTL = Duration.ofMinutes(15);
	private static final Duration REPORT_TTL = Duration.ofMinutes(10);
	private static final Duration VERSION_TTL = Duration.ofDays(30);
	private static final String SECTIONS_KEY = "production:sections:";
	private static final String REPORT_KEY = "report:order-status:";
	private static final String REPORTS_KEY = "report:";
	private static final String VERSION_KEY = "production:version:";

	private final StringRedisTemplate redis;
	private final ObjectMapper mapper;

	public ProductionCache(StringRedisTemplate redis, ObjectMapper objectMapper) {
		this.redis = redis;
		this.mapper = objectMapper.copy().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
	}

	public List<Map<String, Object>> sections(Long tenantId, String table, Supplier<List<Map<String, Object>>> loader) {
		return cached(SECTIONS_KEY + tenantId + ":" + table, SECTIONS_TTL,
				new TypeReference<List<Map<String, Object>>>() {
				}, loader);
	}

	public Map<String, Object> orderStatus(Long tenantId, String request, Supplier<Map<String, Object>> loader) {
		String key = REPORT_KEY + tenantId + ":v" + version(tenantId) + ":" + digest(request);
		return cached(key, REPORT_TTL, new TypeReference<Map<String, Object>>() {
		}, loader);
	}

	public Map<String, Object> report(Long tenantId, String name, String request, Supplier<Map<String, Object>> loader) {
		String key = REPORTS_KEY + name + ":" + tenantId + ":v" + version(tenantId) + ":" + digest(request);
		return cached(key, REPORT_TTL, new TypeReference<Map<String, Object>>() {
		}, loader);
	}

	public void productionChanged(Long tenantId) {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					bump(tenantId);
				}
			});
			return;
		}
		bump(tenantId);
	}

	public void tableChanged(Long tenantId, String table) {
		Runnable evict = () -> {
			try {
				redis.delete(SECTIONS_KEY + tenantId + ":" + table);
			} catch (RuntimeException ex) {
				log.warn("Could not evict sections cache: {}", ex.getMessage());
			}
			bump(tenantId);
		};
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					evict.run();
				}
			});
			return;
		}
		evict.run();
	}

	private void bump(Long tenantId) {
		try {
			String key = VERSION_KEY + tenantId;
			redis.opsForValue().increment(key);
			redis.expire(key, VERSION_TTL);
		} catch (RuntimeException ex) {
			log.warn("Could not bump production cache version: {}", ex.getMessage());
		}
	}

	private String version(Long tenantId) {
		try {
			String value = redis.opsForValue().get(VERSION_KEY + tenantId);
			return value == null ? "0" : value;
		} catch (RuntimeException ex) {
			return "0";
		}
	}

	private <T> T cached(String key, Duration ttl, TypeReference<T> type, Supplier<T> loader) {
		try {
			String json = redis.opsForValue().get(key);
			if (json != null) {
				return mapper.readValue(json, type);
			}
		} catch (Exception ex) {
			log.warn("Redis read failed for {}: {}", key, ex.getMessage());
		}
		T value = loader.get();
		try {
			redis.opsForValue().set(key, mapper.writeValueAsString(value), ttl);
		} catch (Exception ex) {
			log.warn("Redis write failed for {}: {}", key, ex.getMessage());
		}
		return value;
	}

	private static String digest(String text) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash, 0, 16);
		} catch (NoSuchAlgorithmException ex) {
			return Integer.toHexString(text.hashCode());
		}
	}
}
