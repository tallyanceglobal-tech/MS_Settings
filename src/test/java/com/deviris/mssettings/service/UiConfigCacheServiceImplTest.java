package com.deviris.mssettings.service;

import com.deviris.mssettings.service.impl.UiConfigCacheServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UiConfigCacheServiceImplTest {

	@Mock
	private StringRedisTemplate redisTemplate;

	@Mock
	private ValueOperations<String, String> valueOperations;

	@Mock
	private UiConfigJsonBuilder uiConfigJsonBuilder;

	private UiConfigCacheServiceImpl service;

	@BeforeEach
	void setUp() {
		service = new UiConfigCacheServiceImpl(redisTemplate, new ObjectMapper(), uiConfigJsonBuilder);
	}

	@Test
	void getUiConfig_cacheHit_doesNotReadDatabase() throws Exception {
		when(redisTemplate.opsForValue()).thenReturn(valueOperations);
		when(valueOperations.get(UiConfigCacheServiceImpl.ALL_ENTITIES_KEY)).thenReturn(sampleJson());

		Object result = service.getUiConfig(null, null);

		assertThat(result).isInstanceOf(List.class);
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> entities = (List<Map<String, Object>>) result;
		assertThat(entities).hasSize(1);
		assertThat(entities.get(0).get("entityName")).isEqualTo("USER_LOGIN");
		verify(uiConfigJsonBuilder, never()).buildAllEntities();
		verify(valueOperations, never()).set(eq(UiConfigCacheServiceImpl.ALL_ENTITIES_KEY), anyString());
	}

	@Test
	void getUiConfig_cacheMiss_loadsDatabaseAndWritesRedis() {
		when(redisTemplate.opsForValue()).thenReturn(valueOperations);
		when(valueOperations.get(UiConfigCacheServiceImpl.ALL_ENTITIES_KEY)).thenReturn(null);
		when(uiConfigJsonBuilder.buildAllEntities()).thenReturn(List.of(sampleEntity()));

		Object result = service.getUiConfig(null, "USER_LOGIN");

		assertThat(result).isInstanceOf(Map.class);
		@SuppressWarnings("unchecked")
		Map<String, Object> entity = (Map<String, Object>) result;
		assertThat(entity.get("name")).isEqualTo("User Login");
		verify(uiConfigJsonBuilder).buildAllEntities();
		verify(valueOperations).set(eq(UiConfigCacheServiceImpl.ALL_ENTITIES_KEY), anyString());
	}

	@Test
	void refreshFromDatabase_rebuildsRedis() {
		when(redisTemplate.opsForValue()).thenReturn(valueOperations);
		when(uiConfigJsonBuilder.buildAllEntities()).thenReturn(List.of(sampleEntity()));

		boolean written = service.refreshFromDatabase();

		assertThat(written).isTrue();
		verify(uiConfigJsonBuilder).buildAllEntities();
		verify(valueOperations).set(eq(UiConfigCacheServiceImpl.ALL_ENTITIES_KEY), anyString());
	}

	@Test
	void loadFromDatabaseIfMissing_skipsWhenKeyPresent() {
		when(redisTemplate.hasKey(UiConfigCacheServiceImpl.ALL_ENTITIES_KEY)).thenReturn(true);

		boolean written = service.loadFromDatabaseIfMissing();

		assertThat(written).isFalse();
		verify(uiConfigJsonBuilder, never()).buildAllEntities();
	}

	private static Map<String, Object> sampleEntity() {
		Map<String, Object> entity = new LinkedHashMap<>();
		entity.put("configEntityId", 9);
		entity.put("configId", 1);
		entity.put("name", "User Login");
		entity.put("entityName", "USER_LOGIN");
		entity.put("prompt", "User Login");
		entity.put("tabs", List.of());
		return entity;
	}

	private static String sampleJson() throws Exception {
		return new ObjectMapper().writeValueAsString(List.of(sampleEntity()));
	}
}
