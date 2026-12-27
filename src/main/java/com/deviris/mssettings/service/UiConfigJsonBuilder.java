package com.deviris.mssettings.service;

import java.util.List;
import java.util.Map;

public interface UiConfigJsonBuilder {

	/**
	 * Read ui_config, ui_config_entity and ui_config_details and build the nested
	 * entities → tabs → fields JSON the UI already consumes.
	 */
	List<Map<String, Object>> buildAllEntities();
}
