package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.dto.UserProfileResponse;
import com.deviris.mssettings.entity.CoreRole;
import com.deviris.mssettings.entity.CoreUser;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.CoreRoleRepository;
import com.deviris.mssettings.repository.CoreUserRepository;
import com.deviris.mssettings.service.CurrentUserService;
import com.deviris.mssettings.service.ReadableLabels;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.UserProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserProfileServiceImpl implements UserProfileService {

	private final CurrentUserService currentUserService;
	private final CoreUserRepository coreUserRepository;
	private final CoreRoleRepository coreRoleRepository;
	private final RoleAccessService roleAccessService;

	public UserProfileServiceImpl(
			CurrentUserService currentUserService,
			CoreUserRepository coreUserRepository,
			CoreRoleRepository coreRoleRepository,
			RoleAccessService roleAccessService) {
		this.currentUserService = currentUserService;
		this.coreUserRepository = coreUserRepository;
		this.coreRoleRepository = coreRoleRepository;
		this.roleAccessService = roleAccessService;
	}

	@Override
	@Transactional(readOnly = true)
	public UserProfileResponse getCurrentUser() {
		return toResponse(currentUserService.requireCurrentUser());
	}

	@Override
	@Transactional(readOnly = true)
	public UserProfileResponse getByUserId(Long userId) {
		currentUserService.assertSelf(userId);
		CoreUser user = coreUserRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found for userId=" + userId));
		return toResponse(user);
	}

	private UserProfileResponse toResponse(CoreUser user) {
		UserProfileResponse response = new UserProfileResponse();
		response.setUserId(user.getUserId());
		response.setUsername(user.getUsername());
		response.setEmail(user.getEmail());
		response.setFullname(user.getFullname());
		response.setPhoneNumber(user.getPhoneNumber());
		response.setRole(readableRole(user));
		response.setRoleId(user.getRoleId());
		response.setTenantId(roleAccessService.resolveTenantIdForCurrentUser());
		response.setVerified(user.isVerified());
		response.setRegisterDate(user.getRegisterDate());
		response.setRegisterTime(user.getRegisterTime());
		return response;
	}

	private String readableRole(CoreUser user) {
		CoreRole role = user.getRoleId() == null
				? null
				: coreRoleRepository.findById(user.getRoleId()).orElse(null);
		if (role == null) {
			return ReadableLabels.firstReadable(user.getRole());
		}
		return ReadableLabels.firstReadable(role.getRoleName(), role.getAttribute1(), user.getRole());
	}
}
