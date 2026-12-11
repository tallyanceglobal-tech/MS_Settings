package com.deviris.mssettings.service;

public interface UiConfigCacheService {

	/**
	 * @param entityId   optional configEntityId
	 * @param entityName optional entityName (e.g. SERVICE_HEADER_ALL)
	 * @return all entities when both params are empty; otherwise the matching entity
	 */
	Object getUiConfig(Long entityId, String entityName);

	/**
	 * Load classpath ui-config JSON into Redis key {@code ui-config:all}.
	 *
	 * @param overwrite when false, skip if key already exists
	 * @return true if Redis was written
	 */
	boolean loadFromClasspath(boolean overwrite);
}
