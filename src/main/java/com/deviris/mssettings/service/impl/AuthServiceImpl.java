package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.dto.LoginRequest;
import com.deviris.mssettings.dto.LoginResponse;
import com.deviris.mssettings.entity.CoreUser;
import com.deviris.mssettings.exception.UnauthorizedException;
import com.deviris.mssettings.repository.CoreUserRepository;
import com.deviris.mssettings.security.AuthTokenService;
import com.deviris.mssettings.service.AuthService;
import com.deviris.mssettings.service.UiConfigCacheService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class AuthServiceImpl implements AuthService {

	private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

	private final CoreUserRepository coreUserRepository;
	private final PasswordEncoder passwordEncoder;
	private final AuthTokenService authTokenService;
	private final UiConfigCacheService uiConfigCacheService;

	public AuthServiceImpl(
			CoreUserRepository coreUserRepository,
			PasswordEncoder passwordEncoder,
			AuthTokenService authTokenService,
			UiConfigCacheService uiConfigCacheService) {
		this.coreUserRepository = coreUserRepository;
		this.passwordEncoder = passwordEncoder;
		this.authTokenService = authTokenService;
		this.uiConfigCacheService = uiConfigCacheService;
	}

	@Override
	@Transactional(readOnly = true)
	public LoginResponse login(LoginRequest request) {
		String login = request.resolveUsername();
		String rawPassword = request.resolvePassword();

		if (login == null || login.isBlank() || rawPassword == null || rawPassword.isBlank()) {
			throw new UnauthorizedException("Username and password are required.");
		}

		Optional<CoreUser> byUsername = coreUserRepository.findByUsernameIgnoreCase(login);
		CoreUser user = byUsername.orElseGet(() ->
				coreUserRepository.findByEmailIgnoreCase(login)
						.orElseThrow(() -> new UnauthorizedException("Invalid username or password.")));

		if (!user.isVerified()) {
			throw new UnauthorizedException("User is not verified.");
		}

		String stored = user.getPassword();
		boolean matches = stored != null && passwordEncoder.matches(rawPassword, normalizeBcrypt(stored));
		if (!matches) {
			throw new UnauthorizedException("Invalid username or password.");
		}

		refreshUiConfigCache();

		String accessToken = authTokenService.issueAccessToken(
				user.getUserId(), user.getUsername(), user.getRole());

		Map<String, Object> profile = new LinkedHashMap<>();
		profile.put("userId", user.getUserId());
		profile.put("username", user.getUsername());
		profile.put("email", user.getEmail());
		profile.put("fullname", user.getFullname());
		profile.put("role", user.getRole());
		profile.put("tenantId", user.getTenantId());

		return LoginResponse.builder()
				.accessToken(accessToken)
				.tokenType("Bearer")
				.expiresIn(authTokenService.getTtlSeconds())
				.user(profile)
				.build();
	}

	/**
	 * Login is the point where a user starts a new session, so replace Redis
	 * ui-config:all from the database before later GETs read it.
	 */
	private void refreshUiConfigCache() {
		try {
			uiConfigCacheService.refreshFromDatabase();
		} catch (Exception ex) {
			log.error("Failed to rebuild ui-config Redis cache on login: {}", ex.getMessage());
			throw ex;
		}
	}

	/** Spring BCrypt prefers $2a$; accept $2b$ hashes from seed scripts. */
	private static String normalizeBcrypt(String hash) {
		if (hash != null && hash.startsWith("$2b$")) {
			return "$2a$" + hash.substring(4);
		}
		return hash;
	}
}
