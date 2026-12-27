package com.deviris.mssettings.dto;

import java.util.ArrayList;
import java.util.List;

public class MenuCatalogResponse {

	private Long tenantId;
	private String settingMenuType;
	private List<MenuItemResponse> menus = new ArrayList<>();
	private List<SettingGroupResponse> settingGroups = new ArrayList<>();

	public Long getTenantId() {
		return tenantId;
	}

	public void setTenantId(Long tenantId) {
		this.tenantId = tenantId;
	}

	public String getSettingMenuType() {
		return settingMenuType;
	}

	public void setSettingMenuType(String settingMenuType) {
		this.settingMenuType = settingMenuType;
	}

	public List<MenuItemResponse> getMenus() {
		return menus;
	}

	public void setMenus(List<MenuItemResponse> menus) {
		this.menus = menus;
	}

	public List<SettingGroupResponse> getSettingGroups() {
		return settingGroups;
	}

	public void setSettingGroups(List<SettingGroupResponse> settingGroups) {
		this.settingGroups = settingGroups;
	}
}
