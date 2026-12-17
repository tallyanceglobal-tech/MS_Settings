package com.deviris.mssettings.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class LoginRequest {

	/** Accepts username or email from the dynamic login form. */
	private String username;

	private String userName;
	private String user_name;
	private String email;
	private String loginId;
	private String login_id;

	private String password;

	private String userPassword;
	private String user_password;

	public String resolveUsername() {
		return firstNonBlank(username, userName, user_name, email, loginId, login_id);
	}

	public String resolvePassword() {
		return firstNonBlank(password, userPassword, user_password);
	}

	private static String firstNonBlank(String... values) {
		if (values == null) {
			return "";
		}
		for (String value : values) {
			if (value != null && !value.trim().isEmpty()) {
				return value.trim();
			}
		}
		return "";
	}
}
