package com.deviris.mssettings.config;

import com.deviris.mssettings.service.UiConfigCacheService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * If Redis key ui-config:all is missing, build UI config JSON from the database
 * and store it. Later GETs read Redis only until PUT refresh.
 */
@Component
public class UiConfigRedisLoader implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(UiConfigRedisLoader.class);

	private final UiConfigRedisProperties properties;
	private final UiConfigCacheService uiConfigCacheService;

	public UiConfigRedisLoader(UiConfigRedisProperties properties, UiConfigCacheService uiConfigCacheService) {
		this.properties = properties;
		this.uiConfigCacheService = uiConfigCacheService;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (!properties.isAutoLoad()) {
			log.info("ui-config.redis.auto-load=false; skip Redis seed");
			return;
		}
		try {
			boolean written = uiConfigCacheService.loadFromDatabaseIfMissing();
			if (written) {
				log.info("ui-config:all seeded from database");
			}
		} catch (Exception ex) {
			log.error("Failed to auto-load ui-config into Redis from the database. "
					+ "Start Redis and restart the app, or PUT /api/internal/v1/ui-config. Cause: {}", ex.getMessage());
		}
	}
}
