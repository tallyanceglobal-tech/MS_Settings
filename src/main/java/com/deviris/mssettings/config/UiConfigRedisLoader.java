package com.deviris.mssettings.config;

import com.deviris.mssettings.service.UiConfigCacheService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * On startup, rebuild Redis key ui-config:all from the database so a persisted
 * Redis volume cannot keep serving a previous entity catalog after deploy.
 * Later GETs read Redis until the next login or PUT refresh.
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
			boolean written = uiConfigCacheService.refreshFromDatabase();
			if (written) {
				log.info("ui-config:all rebuilt from database");
			}
		} catch (Exception ex) {
			log.error("Failed to rebuild ui-config in Redis from the database. "
					+ "Start Redis and restart the app, or PUT /api/internal/v1/ui-config. Cause: {}", ex.getMessage());
		}
	}
}
