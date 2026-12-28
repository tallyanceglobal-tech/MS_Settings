package com.deviris.mssettings.service;

import java.util.List;
import java.util.Map;

public interface DynamicEntityService {

	List<Map<String, Object>> list(String entityKey, String fields);

	List<Map<String, Object>> list(String entityKey, String fields, String filterField, String filterValue);

	Map<String, Object> getById(String entityKey, String id, String fields);

	Map<String, Object> create(String entityKey, Map<String, Object> body);

	Map<String, Object> update(String entityKey, String id, Map<String, Object> body);
}
