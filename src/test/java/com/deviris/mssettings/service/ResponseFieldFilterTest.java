package com.deviris.mssettings.service;

import com.deviris.mssettings.dto.UserProfileResponse;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResponseFieldFilterTest {

	private ResponseFieldFilter filter;

	@BeforeEach
	void setUp() {
		filter = new ResponseFieldFilter(new ObjectMapper());
	}

	@Test
	void omittedFieldsKeepOriginalBody() {
		Map<String, Object> body = Map.of("username", "sam", "email", "sam@example.com");
		assertThat(filter.apply(body, null)).isSameAs(body);
		assertThat(filter.apply(body, "  ")).isSameAs(body);
	}

	@Test
	void projectsOnlyRequestedKeys() {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("username", "sam");
		body.put("email", "sam@example.com");
		body.put("fullname", "Sam");

		@SuppressWarnings("unchecked")
		Map<String, Object> projected = (Map<String, Object>) filter.apply(body, "username,email");

		assertThat(projected).containsOnlyKeys("username", "email");
		assertThat(projected.get("username")).isEqualTo("sam");
		assertThat(projected.get("email")).isEqualTo("sam@example.com");
	}

	@Test
	void unknownFieldReturnsFriendly400() {
		assertThatThrownBy(() -> filter.apply(Map.of("username", "sam"), "notAField"))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessage("The field 'notAField' is not available.");
	}

	@Test
	void secretKeysAreNeverReturnedEvenIfRequested() {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("username", "sam");
		body.put("password", "hash");
		body.put("twoFactorSecret", "abc");

		assertThatThrownBy(() -> filter.apply(body, "password"))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessage("The field 'password' is not available.");

		@SuppressWarnings("unchecked")
		Map<String, Object> projected = (Map<String, Object>) filter.apply(body, "username");
		assertThat(projected).containsOnlyKeys("username");
	}

	@Test
	void projectsUserProfileBean() {
		UserProfileResponse user = new UserProfileResponse();
		user.setUserId(1L);
		user.setUsername("admin");
		user.setEmail("admin@example.com");
		user.setFullname("Admin");

		@SuppressWarnings("unchecked")
		Map<String, Object> projected = (Map<String, Object>) filter.apply(user, "username,email");

		assertThat(projected).containsOnlyKeys("username", "email");
		assertThat(projected.get("username")).isEqualTo("admin");
	}

	@Test
	void emptyListWithFieldsReturnsEmptyList() {
		assertThat(filter.apply(List.of(), "contactId,contactName")).isEqualTo(List.of());
	}

	@Test
	void validateKnownRejectsUnknownDynamicField() {
		assertThatThrownBy(() -> filter.validateKnown(List.of("missing"), Set.of("username", "email", "id")))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessage("The field 'missing' is not available.");
	}
}
