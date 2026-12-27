package com.deviris.mssettings.service;

import com.deviris.mssettings.dto.MenuCatalogResponse;
import com.deviris.mssettings.entity.CoreSettingMenu;

import java.util.List;

public interface MenuCatalogService {

	MenuCatalogResponse getCatalogForCurrentUser();

	List<CoreSettingMenu> menusForTenant(Long tenantId);
}
