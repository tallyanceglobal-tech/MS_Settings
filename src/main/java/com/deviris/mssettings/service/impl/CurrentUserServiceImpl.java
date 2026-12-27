package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.CoreUser;
import com.deviris.mssettings.exception.ForbiddenException;
import com.deviris.mssettings.exception.UnauthorizedException;
import com.deviris.mssettings.repository.CoreUserRepository;
import com.deviris.mssettings.security.AuthContext;
import com.deviris.mssettings.service.CurrentUserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class CurrentUserServiceImpl implements CurrentUserService {

	private final CoreUserRepository coreUserRepository;

	public CurrentUserServiceImpl(CoreUserRepository coreUserRepository) {
		this.coreUserRepository = coreUserRepository;
	}

	@Override
	public Long requireCurrentUserId() {
		Map<String, Object> claims = AuthContext.get();
		if (claims == null || claims.get("userId") == null) {
			throw new UnauthorizedException("Authentication required.");
		}
		Object raw = claims.get("userId");
		if (raw instanceof Number number) {
			return number.longValue();
		}
		try {
			return Long.parseLong(String.valueOf(raw));
		} catch (NumberFormatException ex) {
			throw new UnauthorizedException("Invalid access token subject.");
		}
	}

	@Override
	@Transactional(readOnly = true)
	public CoreUser requireCurrentUser() {
		Long userId = requireCurrentUserId();
		return coreUserRepository.findById(userId)
				.orElseThrow(() -> new UnauthorizedException("Authenticated user was not found."));
	}

	@Override
	public void assertSelf(Long userId) {
		if (userId == null || !userId.equals(requireCurrentUserId())) {
			throw new ForbiddenException("You can only access the signed-in user's data.");
		}
	}
}
