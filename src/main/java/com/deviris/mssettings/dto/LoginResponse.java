package com.deviris.mssettings.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

import java.util.Map;

@Getter
@Builder
public class LoginResponse {

	@JsonProperty("access_token")
	private final String accessToken;

	@JsonProperty("token_type")
	private final String tokenType;

	@JsonProperty("expires_in")
	private final long expiresIn;

	private final Map<String, Object> user;
}
