package com.deviris.mssettings.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "ui-config.redis")
public class UiConfigRedisProperties {

	/**
	 * If true, build UI config JSON from the database into Redis when the key is missing (startup).
	 */
	private boolean autoLoad = true;

	public boolean isAutoLoad() {
		return autoLoad;
	}

	public void setAutoLoad(boolean autoLoad) {
		this.autoLoad = autoLoad;
	}
}
