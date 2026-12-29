package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.dto.PermissionResponse;
import com.deviris.mssettings.dto.RoleAccessResponse;
import com.deviris.mssettings.entity.CorePermission;
import com.deviris.mssettings.entity.CoreRole;
import com.deviris.mssettings.entity.CoreRolePermission;
import com.deviris.mssettings.entity.CoreUser;
import com.deviris.mssettings.entity.TenantPreference;
import com.deviris.mssettings.exception.ForbiddenException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.CorePermissionRepository;
import com.deviris.mssettings.repository.CoreRolePermissionRepository;
import com.deviris.mssettings.repository.CoreRoleRepository;
import com.deviris.mssettings.repository.CoreUserRepository;
import com.deviris.mssettings.repository.TenantPreferenceRepository;
import com.deviris.mssettings.service.CurrentUserService;
import com.deviris.mssettings.service.ReadableLabels;
import com.deviris.mssettings.service.RoleAccessService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RoleAccessServiceImpl implements RoleAccessService {

	private final CurrentUserService currentUserService;
	private final CoreUserRepository coreUserRepository;
	private final CoreRoleRepository coreRoleRepository;
	private final CoreRolePermissionRepository coreRolePermissionRepository;
	private final CorePermissionRepository corePermissionRepository;
	private final TenantPreferenceRepository tenantPreferenceRepository;

	public RoleAccessServiceImpl(
			CurrentUserService currentUserService,
			CoreUserRepository coreUserRepository,
			CoreRoleRepository coreRoleRepository,
			CoreRolePermissionRepository coreRolePermissionRepository,
			CorePermissionRepository corePermissionRepository,
			TenantPreferenceRepository tenantPreferenceRepository) {
		this.currentUserService = currentUserService;
		this.coreUserRepository = coreUserRepository;
		this.coreRoleRepository = coreRoleRepository;
		this.coreRolePermissionRepository = coreRolePermissionRepository;
		this.corePermissionRepository = corePermissionRepository;
		this.tenantPreferenceRepository = tenantPreferenceRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public RoleAccessResponse getAccessForCurrentUser() {
		return getAccessForUser(currentUserService.requireCurrentUserId());
	}

	@Override
	@Transactional(readOnly = true)
	public RoleAccessResponse getAccessForUser(Long userId) {
		currentUserService.assertSelf(userId);
		CoreUser user = coreUserRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found for userId=" + userId));
		if (user.getRoleId() == null) {
			throw new ForbiddenException("User is not assigned to a role.");
		}

		CoreRole role = coreRoleRepository.findById(user.getRoleId())
				.orElseThrow(() -> new ResourceNotFoundException("Role not found for roleId=" + user.getRoleId()));

		List<CoreRolePermission> links = coreRolePermissionRepository.findByRoleId(role.getRoleId());
		Set<Long> perIds = links.stream()
				.map(CoreRolePermission::getPerId)
				.collect(Collectors.toCollection(LinkedHashSet::new));
		List<CorePermission> permissions = perIds.isEmpty()
				? List.of()
				: corePermissionRepository.findByPerIdIn(perIds);

		RoleAccessResponse response = new RoleAccessResponse();
		response.setUserId(user.getUserId());
		response.setRoleId(role.getRoleId());
		response.setAttribute1(role.getAttribute1());
		response.setRoleName(ReadableLabels.firstReadable(role.getRoleName(), role.getAttribute1()));
		response.setTenantId(resolveTenantId(user, links, role));
		List<PermissionResponse> permissionRows = new ArrayList<>();
		for (CorePermission permission : permissions) {
			PermissionResponse row = new PermissionResponse();
			row.setPerId(permission.getPerId());
			row.setPerName(permission.getPerName());
			row.setPerDescription(permission.getPerDescription());
			row.setReadOnly(permission.getReadOnly());
			permissionRows.add(row);
		}
		response.setPermissions(permissionRows);
		return response;
	}

	@Override
	@Transactional(readOnly = true)
	public Set<String> permissionNamesForCurrentUser() {
		RoleAccessResponse access = getAccessForCurrentUser();
		Set<String> names = new LinkedHashSet<>();
		for (PermissionResponse permission : access.getPermissions()) {
			if (StringUtils.hasText(permission.getPerName())) {
				names.add(permission.getPerName().trim().toLowerCase(Locale.ROOT));
			}
		}
		return names;
	}

	@Override
	@Transactional(readOnly = true)
	public Long resolveTenantIdForCurrentUser() {
		CoreUser user = currentUserService.requireCurrentUser();
		List<CoreRolePermission> links = user.getRoleId() == null
				? List.of()
				: coreRolePermissionRepository.findByRoleId(user.getRoleId());
		CoreRole role = user.getRoleId() == null
				? null
				: coreRoleRepository.findById(user.getRoleId()).orElse(null);
		return resolveTenantId(user, links, role);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean currentUserHasPermission(String perName) {
		if (!StringUtils.hasText(perName)) {
			return true;
		}
		return permissionNamesForCurrentUser().contains(perName.trim().toLowerCase(Locale.ROOT));
	}

	@Override
	@Transactional(readOnly = true)
	public boolean currentUserPermissionIsReadOnly(String perName) {
		if (!StringUtils.hasText(perName)) {
			return false;
		}
		String expected = perName.trim().toLowerCase(Locale.ROOT);
		RoleAccessResponse access = getAccessForCurrentUser();
		for (PermissionResponse permission : access.getPermissions()) {
			if (permission.getPerName() != null
					&& expected.equals(permission.getPerName().trim().toLowerCase(Locale.ROOT))) {
				String readOnly = permission.getReadOnly();
				return StringUtils.hasText(readOnly) && "Y".equalsIgnoreCase(readOnly.trim());
			}
		}
		return false;
	}

	private Long resolveTenantId(CoreUser user, List<CoreRolePermission> links, CoreRole role) {
		if (isAssignedTenant(user.getTenantId())) {
			return user.getTenantId();
		}
		for (CoreRolePermission link : links) {
			if (isAssignedTenant(link.getTenantId())) {
				return link.getTenantId();
			}
		}
		if (role != null && isAssignedTenant(role.getTenantId())) {
			return role.getTenantId();
		}
		List<TenantPreference> tenants = tenantPreferenceRepository.findAll();
		if (tenants.size() == 1) {
			return tenants.get(0).getTenantId();
		}
		return user.getTenantId();
	}

	private static boolean isAssignedTenant(Long tenantId) {
		return tenantId != null && tenantId >= 0;
	}
}
