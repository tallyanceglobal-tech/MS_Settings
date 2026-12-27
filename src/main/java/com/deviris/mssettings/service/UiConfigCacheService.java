package com.deviris.mssettings.service;

public interface UiConfigCacheService {

	/**
	 * @param entityId   optional configEntityId
	 * @param entityName optional entityName (e.g. USER_LOGIN)
	 * @return all entities when both params are empty; otherwise the matching entity
	 */
	Object getUiConfig(Long entityId, String entityName);

	/**
	 * Rebuild Redis key {@code ui-config:all} from ui_config, ui_config_entity and ui_config_details.
	 *
	 * @return true if Redis was written
	 */
	boolean refreshFromDatabase();

	/**
	 * Seed Redis from the database when the key is missing.
	 *
	 * @return true if Redis was written
	 */
	boolean loadFromDatabaseIfMissing();
}
