package com.deviris.mssettings.controller;

import com.deviris.mssettings.dto.MenuCatalogResponse;
import com.deviris.mssettings.service.MenuCatalogService;
import com.deviris.mssettings.service.ResponseFieldFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({
		"/api/internal/v1/setting-menus",
		"/api/external/v1/setting-menus"
})
@Tag(name = "Menus", description = "Permission-filtered menus and settings from core_setting_menu")
public class MenuController {

	private final MenuCatalogService menuCatalogService;
	private final ResponseFieldFilter responseFieldFilter;

	public MenuController(MenuCatalogService menuCatalogService, ResponseFieldFilter responseFieldFilter) {
		this.menuCatalogService = menuCatalogService;
		this.responseFieldFilter = responseFieldFilter;
	}

	@GetMapping
	@Operation(summary = "Get menus ordered by seq_no and settings grouped by group_name / group_sub_seq_no. Optional fields= keeps only those top-level keys.")
	public ResponseEntity<?> getMenus(
			@Parameter(description = "Comma-separated top-level fields to include, e.g. menus,settingGroups")
			@RequestParam(required = false) String fields) {
		MenuCatalogResponse catalog = menuCatalogService.getCatalogForCurrentUser();
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(catalog);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(catalog, fields));
	}
}
