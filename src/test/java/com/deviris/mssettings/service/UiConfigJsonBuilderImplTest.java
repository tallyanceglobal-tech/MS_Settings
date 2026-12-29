package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.UiConfig;
import com.deviris.mssettings.entity.UiConfigDetail;
import com.deviris.mssettings.entity.UiConfigEntity;
import com.deviris.mssettings.repository.UiConfigDetailRepository;
import com.deviris.mssettings.repository.UiConfigEntityRepository;
import com.deviris.mssettings.repository.UiConfigRepository;
import com.deviris.mssettings.service.impl.UiConfigJsonBuilderImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UiConfigJsonBuilderImplTest {

	@Mock
	private UiConfigRepository uiConfigRepository;

	@Mock
	private UiConfigEntityRepository uiConfigEntityRepository;

	@Mock
	private UiConfigDetailRepository uiConfigDetailRepository;

	@InjectMocks
	private UiConfigJsonBuilderImpl builder;

	@Test
	void buildAllEntities_nestsTabsAndFieldsInUiContract() {
		UiConfig config = new UiConfig();
		config.setConfigId(1L);
		when(uiConfigRepository.findAll()).thenReturn(List.of(config));

		UiConfigEntity entity = new UiConfigEntity();
		entity.setConfigEntityId(5L);
		entity.setConfigId(1L);
		entity.setName("User");
		entity.setEntityName("WorkOrder");
		entity.setSeqNo(1L);
		entity.setConfigType("FORM");
		when(uiConfigEntityRepository.findAllByOrderBySeqNoAscConfigEntityIdAsc()).thenReturn(List.of(entity));

		UiConfigDetail tab = new UiConfigDetail();
		tab.setConfigDetailsId(96L);
		tab.setConfigEntityId(5L);
		tab.setObjType("TAB");
		tab.setTabName("User");
		tab.setTabSeqNo("1");
		tab.setPrompt("User");
		tab.setVisible("Y");

		UiConfigDetail field = new UiConfigDetail();
		field.setConfigDetailsId(99L);
		field.setConfigEntityId(5L);
		field.setObjType("FIELD");
		field.setJavaName("email");
		field.setDbName("email");
		field.setPrompt("Email");
		field.setVisible("Y");
		field.setRequired("Y");
		field.setIsMandatory("Y");
		field.setFieldType("TEXT");
		field.setDataType("VARCHAR");
		field.setFieldPosition("LFT");
		field.setFieldSeqNo("30");
		field.setTabName("User");
		field.setAttributeJson("{\"lovFill\":{\"fullname\":\"name\"},\"defaultValue\":\"DRAFT\",\"disabled\":\"Y\"}");
		field.setDependentOn("custAccountId");

		when(uiConfigDetailRepository.findByConfigEntityIdIn(anyCollection())).thenReturn(List.of(tab, field));

		List<Map<String, Object>> entities = builder.buildAllEntities();

		assertThat(entities).hasSize(1);
		Map<String, Object> json = entities.get(0);
		assertThat(json.get("configEntityId")).isEqualTo(5L);
		assertThat(json.get("name")).isEqualTo("User");
		assertThat(json.get("entityName")).isEqualTo("WorkOrder");
		assertThat(json.get("prompt")).isEqualTo("User");
		assertThat(json.get("configType")).isEqualTo("FORM");

		@SuppressWarnings("unchecked")
		List<Map<String, Object>> tabs = (List<Map<String, Object>>) json.get("tabs");
		assertThat(tabs).hasSize(1);
		assertThat(tabs.get(0).get("tabName")).isEqualTo("User");

		@SuppressWarnings("unchecked")
		List<Map<String, Object>> fields = (List<Map<String, Object>>) tabs.get(0).get("fields");
		assertThat(fields).hasSize(1);
		assertThat(fields.get(0).get("javaName")).isEqualTo("email");
		assertThat(fields.get(0).get("fieldType")).isEqualTo("EMAIL");
		assertThat(fields.get(0).get("dataType")).isEqualTo("string");
		assertThat(fields.get(0).get("required")).isEqualTo("Y");
		assertThat(fields.get(0).get("attributeJson")).isEqualTo("{\"lovFill\":{\"fullname\":\"name\"},\"defaultValue\":\"DRAFT\",\"disabled\":\"Y\"}");
		assertThat(fields.get(0).get("dependentOn")).isEqualTo("custAccountId");
		assertThat(fields.get(0).get("defaultValue")).isEqualTo("DRAFT");
		assertThat(fields.get(0).get("disabled")).isEqualTo("Y");
	}

	@Test
	void buildAllEntities_mapsBooleanFieldsToCheckbox() {
		UiConfig config = new UiConfig();
		config.setConfigId(1L);
		when(uiConfigRepository.findAll()).thenReturn(List.of(config));

		UiConfigEntity entity = new UiConfigEntity();
		entity.setConfigEntityId(5L);
		entity.setConfigId(1L);
		entity.setName("User");
		entity.setEntityName("WorkOrder");
		entity.setSeqNo(1L);
		entity.setConfigType("FORM");
		when(uiConfigEntityRepository.findAllByOrderBySeqNoAscConfigEntityIdAsc()).thenReturn(List.of(entity));

		UiConfigDetail field = new UiConfigDetail();
		field.setConfigDetailsId(104L);
		field.setConfigEntityId(5L);
		field.setObjType("FIELD");
		field.setJavaName("verified");
		field.setDbName("verified");
		field.setPrompt("Verified");
		field.setVisible("Y");
		field.setRequired("Y");
		field.setFieldType("CHECKBOX");
		field.setDataType("BOOLEAN");
		field.setTabName("User");

		when(uiConfigDetailRepository.findByConfigEntityIdIn(anyCollection())).thenReturn(List.of(field));

		List<Map<String, Object>> entities = builder.buildAllEntities();
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> tabs = (List<Map<String, Object>>) entities.get(0).get("tabs");
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> fields = (List<Map<String, Object>>) tabs.get(0).get("fields");

		assertThat(fields.get(0).get("dataType")).isEqualTo("boolean");
		assertThat(fields.get(0).get("fieldType")).isEqualTo("CHECKBOX");
		assertThat(fields.get(0).get("prompt")).isEqualTo("Verified");
	}
}
