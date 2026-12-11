package com.deviris.mssettings.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "ui-config.redis")
public class UiConfigRedisProperties {

	/**
	 * If true, load classpath ui-config JSON into Redis when key is missing (startup).
	 */
	private boolean autoLoad = true;

	/**
	 * Classpath location of the nested entities JSON.
	 */
	private String classpathResource = "ui-config/ui-config-all-entities.json";

	public boolean isAutoLoad() {
		return autoLoad;
	}

	public void setAutoLoad(boolean autoLoad) {
		this.autoLoad = autoLoad;
	}

	public String getClasspathResource() {
		return classpathResource;
	}

	public void setClasspathResource(String classpathResource) {
		this.classpathResource = classpathResource;
	}
}
