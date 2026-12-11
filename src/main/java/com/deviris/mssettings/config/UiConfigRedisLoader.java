package com.deviris.mssettings.config;

import com.deviris.mssettings.service.UiConfigCacheService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Same behaviour local and server: if Redis key ui-config:all is missing,
 * load packaged classpath JSON once at startup.
 */
@Component
public class UiConfigRedisLoader implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(UiConfigRedisLoader.class);

	@Autowired
	private UiConfigRedisProperties properties;

	@Autowired
	private UiConfigCacheService uiConfigCacheService;

	@Override
	public void run(ApplicationArguments args) {
		if (!properties.isAutoLoad()) {
			log.info("ui-config.redis.auto-load=false; skip Redis seed");
			return;
		}
		try {
			boolean written = uiConfigCacheService.loadFromClasspath(false);
			if (written) {
				log.info("ui-config:all seeded from classpath");
			}
		} catch (Exception ex) {
			log.error("Failed to auto-load ui-config into Redis. "
					+ "Start Redis (docker compose up -d) and restart the app. Cause: {}", ex.getMessage());
		}
	}
}
