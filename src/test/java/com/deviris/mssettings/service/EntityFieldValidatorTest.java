package com.deviris.mssettings.service;

import com.deviris.mssettings.exception.InvalidRequestException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EntityFieldValidatorTest {

	@Test
	void emailMustContainAtSignAndDomain() {
		Map<String, Object> email = field("email", "Email", "TEXT_BOX", "Y", "255");

		assertThatThrownBy(() -> EntityFieldValidator.validate(email, "not-an-email", true, true, "Email", 255))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessage("Email must be a valid email address.");

		assertThatThrownBy(() -> EntityFieldValidator.validate(email, "user@gmail", true, true, "Email", 255))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessage("Email must be a valid email address.");

		assertThatCode(() -> EntityFieldValidator.validate(email, "user@gmail.com", true, true, "Email", 255))
				.doesNotThrowAnyException();
	}

	@Test
	void phoneUsesDigitsAndConfiguredLength() {
		Map<String, Object> phone = field("phoneNumber", "Phone Number", "TEXT_BOX", "Y", "20");

		assertThatThrownBy(() -> EntityFieldValidator.validate(phone, "98-abc", true, true, "Phone Number", 20))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessage("Phone Number must contain digits only.");

		assertThatThrownBy(() -> EntityFieldValidator.validate(phone, "123456789012345678901", true, true, "Phone Number", 20))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessage("Phone Number cannot be longer than 20 characters.");

		assertThatCode(() -> EntityFieldValidator.validate(phone, "90000034801", true, true, "Phone Number", 20))
				.doesNotThrowAnyException();
	}

	@Test
	void optionalBlankFieldsSkipRequiredAndFormatChecks() {
		Map<String, Object> role = field("role", "Role", "TEXT_BOX", "N", "255");

		assertThatCode(() -> EntityFieldValidator.validate(role, "", true, true, "Role", 255))
				.doesNotThrowAnyException();
		assertThatCode(() -> EntityFieldValidator.validate(role, null, true, false, "Role", 255))
				.doesNotThrowAnyException();
	}

	@Test
	void hiddenAndDisabledFieldsAreIgnored() {
		Map<String, Object> hidden = Map.of(
				"javaName", "userId",
				"dbName", "user_id",
				"prompt", "User Id",
				"visible", "N",
				"required", "Y",
				"systemRestrict", "Y",
				"fieldType", "HIDDEN");

		assertThatCode(() -> EntityFieldValidator.validate(hidden, null, true, false, "User Id", 18))
				.doesNotThrowAnyException();
	}

	@Test
	void passwordMayStayBlankOnUpdateWhenRequired() {
		Map<String, Object> password = field("password", "Password", "PASSWORD", "Y", "8-255");

		assertThatCode(() -> EntityFieldValidator.validate(password, "", false, true, "Password", 255))
				.doesNotThrowAnyException();
		assertThatThrownBy(() -> EntityFieldValidator.validate(password, "short", false, true, "Password", 255))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessage("Password must be at least 8 characters.");
	}

	private static Map<String, Object> field(
			String javaName,
			String prompt,
			String fieldType,
			String required,
			String fieldSize) {
		return Map.of(
				"javaName", javaName,
				"dbName", javaName,
				"prompt", prompt,
				"visible", "Y",
				"required", required,
				"isMandatory", required,
				"systemRestrict", "N",
				"fieldType", fieldType,
				"fieldSize", fieldSize,
				"dataType", "string");
	}
}
