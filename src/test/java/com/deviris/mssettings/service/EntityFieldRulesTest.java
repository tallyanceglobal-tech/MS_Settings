package com.deviris.mssettings.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EntityFieldRulesTest {

	@Test
	void hiddenOrDisabledOrInvisibleFieldsAreNotTreatable() {
		assertThat(EntityFieldRules.isTreatable(Map.of(
				"javaName", "userId",
				"dbName", "user_id",
				"visible", "N",
				"required", "N",
				"systemRestrict", "Y",
				"fieldType", "HIDDEN"))).isFalse();

		assertThat(EntityFieldRules.isTreatable(Map.of(
				"javaName", "secret",
				"dbName", "secret",
				"visible", "Y",
				"required", "Y",
				"systemRestrict", "Y",
				"fieldType", "TEXT_BOX"))).isFalse();
	}

	@Test
	void optionalVisibleFieldsRemainTreatableWithoutRequiredValidation() {
		Map<String, Object> role = Map.of(
				"javaName", "role",
				"dbName", "role",
				"visible", "Y",
				"required", "N",
				"isMandatory", "N",
				"systemRestrict", "N",
				"fieldType", "TEXT_BOX");

		assertThat(EntityFieldRules.isTreatable(role)).isTrue();
		assertThat(EntityFieldRules.isRequired(role)).isFalse();
	}

	@Test
	void requiredVisibleEnabledFieldsAreTreatableAndRequired() {
		Map<String, Object> email = Map.of(
				"javaName", "email",
				"dbName", "email",
				"visible", "Y",
				"required", "Y",
				"systemRestrict", "N",
				"fieldType", "TEXT_BOX");

		assertThat(EntityFieldRules.isTreatable(email)).isTrue();
		assertThat(EntityFieldRules.isRequired(email)).isTrue();
		assertThat(EntityFieldRules.isEmail(email)).isTrue();
	}

	@Test
	void emailAndPhoneAreDetectedFromConfigWithoutEntityHardcoding() {
		assertThat(EntityFieldRules.isEmail(Map.of("javaName", "contactEmail", "fieldType", "TEXT_BOX"))).isTrue();
		assertThat(EntityFieldRules.isPhone(Map.of("javaName", "phoneNumber", "fieldType", "TEXT_BOX"))).isTrue();
		assertThat(EntityFieldRules.isValidEmail("user@gmail.com")).isTrue();
		assertThat(EntityFieldRules.isValidEmail("user@gmail")).isFalse();
		assertThat(EntityFieldRules.isValidPhone("90000034801")).isTrue();
		assertThat(EntityFieldRules.parseFieldSize("8-20").min()).isEqualTo(8);
		assertThat(EntityFieldRules.parseFieldSize("8-20").max()).isEqualTo(20);
	}

	@Test
	void readOnlyAndDefaultValueComeFromUiConfig() {
		Map<String, Object> status = Map.of(
				"javaName", "status",
				"dbName", "status",
				"visible", "Y",
				"required", "Y",
				"systemRestrict", "N",
				"fieldType", "TEXT",
				"attributeJson", "{\"defaultValue\":\"DRAFT\",\"disabled\":\"Y\"}");

		assertThat(EntityFieldRules.isTreatable(status)).isTrue();
		assertThat(EntityFieldRules.isReadOnly(status)).isTrue();
		assertThat(EntityFieldRules.defaultValue(status)).isEqualTo("DRAFT");
		assertThat(EntityFieldRules.isDisabled(status)).isFalse();
	}

	@Test
	void passwordAndTwoFactorSecretAreSecrets() {
		assertThat(EntityFieldRules.isSecret(Map.of("javaName", "password", "fieldType", "PASSWORD"))).isTrue();
		assertThat(EntityFieldRules.isSecretName("twoFactorSecret")).isTrue();
		assertThat(EntityFieldRules.isSecretName("two_factor_secret")).isTrue();
		assertThat(EntityFieldRules.isSecretName("username")).isFalse();
	}
}
