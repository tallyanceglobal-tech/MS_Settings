package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.dto.MenuCatalogResponse;
import com.deviris.mssettings.dto.MenuItemResponse;
import com.deviris.mssettings.dto.SettingGroupResponse;
import com.deviris.mssettings.entity.CoreSettingMenu;
import com.deviris.mssettings.repository.CoreSettingMenuRepository;
import com.deviris.mssettings.service.MenuCatalogService;
import com.deviris.mssettings.service.RoleAccessService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class MenuCatalogServiceImpl implements MenuCatalogService {

	private final CoreSettingMenuRepository menuRepository;
	private final RoleAccessService roleAccessService;

	public MenuCatalogServiceImpl(
			CoreSettingMenuRepository menuRepository,
			RoleAccessService roleAccessService) {
		this.menuRepository = menuRepository;
		this.roleAccessService = roleAccessService;
	}

	@Override
	@Transactional(readOnly = true)
	public MenuCatalogResponse getCatalogForCurrentUser() {
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		Set<String> permissions = roleAccessService.permissionNamesForCurrentUser();
		List<CoreSettingMenu> rows = menusForTenant(tenantId).stream()
				.filter(row -> isPermitted(row, permissions))
				.toList();

		List<CoreSettingMenu> topLevel = new ArrayList<>();
		List<CoreSettingMenu> grouped = new ArrayList<>();
		String settingMenuType = null;
		for (CoreSettingMenu row : rows) {
			if (isSettingEntry(row)) {
				grouped.add(row);
				if (settingMenuType == null && StringUtils.hasText(row.getMenuType())) {
					settingMenuType = row.getMenuType().trim();
				}
			} else {
				topLevel.add(row);
			}
		}

		topLevel.sort(Comparator
				.comparing(CoreSettingMenu::getSeqNo, Comparator.nullsLast(Long::compareTo))
				.thenComparing(CoreSettingMenu::getMenuId, Comparator.nullsLast(Long::compareTo)));

		Map<String, List<CoreSettingMenu>> byGroup = new LinkedHashMap<>();
		grouped.sort(Comparator
				.comparing(CoreSettingMenu::getGroupSubSeqNo, Comparator.nullsLast(Long::compareTo))
				.thenComparing(CoreSettingMenu::getMenuId, Comparator.nullsLast(Long::compareTo)));
		for (CoreSettingMenu row : grouped) {
			String groupName = hasGroupName(row) ? row.getGroupName().trim() : row.getMenuType();
			byGroup.computeIfAbsent(groupName, key -> new ArrayList<>()).add(row);
		}

		List<SettingGroupResponse> groups = new ArrayList<>();
		for (Map.Entry<String, List<CoreSettingMenu>> entry : byGroup.entrySet()) {
			SettingGroupResponse group = new SettingGroupResponse();
			group.setGroupName(entry.getKey());
			Long minSeq = entry.getValue().stream()
					.map(CoreSettingMenu::getGroupSubSeqNo)
					.filter(v -> v != null)
					.min(Long::compareTo)
					.orElse(null);
			group.setSeqNo(minSeq);
			group.setItems(entry.getValue().stream().map(this::toItem).toList());
			groups.add(group);
		}
		groups.sort(Comparator
				.comparing(SettingGroupResponse::getSeqNo, Comparator.nullsLast(Long::compareTo))
				.thenComparing(MenuCatalogServiceImpl::minMenuId, Comparator.nullsLast(Long::compareTo))
				.thenComparing(SettingGroupResponse::getGroupName, Comparator.nullsLast(String::compareToIgnoreCase)));

		MenuCatalogResponse response = new MenuCatalogResponse();
		response.setTenantId(tenantId);
		response.setSettingMenuType(settingMenuType);
		response.setMenus(topLevel.stream().map(this::toItem).toList());
		response.setSettingGroups(groups);
		return response;
	}

	@Override
	@Transactional(readOnly = true)
	public List<CoreSettingMenu> menusForTenant(Long tenantId) {
		if (tenantId != null) {
			List<CoreSettingMenu> tenantRows = menuRepository.findByTenantId(tenantId);
			if (!tenantRows.isEmpty()) {
				return tenantRows;
			}
		}
		return menuRepository.findByTenantIdIsNull();
	}

	private boolean isSettingEntry(CoreSettingMenu row) {
		if (isMenuType(row, "MENU")) {
			return false;
		}
		if (isMenuType(row, "SETTING")) {
			return true;
		}
		return hasGroupName(row) || row.getGroupSubSeqNo() != null;
	}

	private static boolean isMenuType(CoreSettingMenu row, String expected) {
		return StringUtils.hasText(row.getMenuType()) && expected.equalsIgnoreCase(row.getMenuType().trim());
	}

	private static boolean hasGroupName(CoreSettingMenu row) {
		if (!StringUtils.hasText(row.getGroupName())) {
			return false;
		}
		return !"null".equalsIgnoreCase(row.getGroupName().trim());
	}

	private static Long minMenuId(SettingGroupResponse group) {
		return group.getItems().stream()
				.map(MenuItemResponse::getMenuId)
				.filter(id -> id != null)
				.min(Long::compareTo)
				.orElse(null);
	}

	private boolean isPermitted(CoreSettingMenu row, Set<String> permissions) {
		if (!StringUtils.hasText(row.getPerName())) {
			return true;
		}
		return permissions.contains(row.getPerName().trim().toLowerCase(Locale.ROOT));
	}

	private MenuItemResponse toItem(CoreSettingMenu row) {
		MenuItemResponse item = new MenuItemResponse();
		item.setMenuId(row.getMenuId());
		item.setUiName(row.getUiName());
		item.setSeqNo(row.getSeqNo());
		item.setMenuType(row.getMenuType());
		item.setUiIcon(row.getUiIcon());
		item.setGroupName(row.getGroupName());
		item.setGroupSubSeqNo(row.getGroupSubSeqNo());
		item.setPerName(row.getPerName());
		item.setUiUrl(row.getUiUrl());
		item.setTenantId(row.getTenantId());
		return item;
	}
}
