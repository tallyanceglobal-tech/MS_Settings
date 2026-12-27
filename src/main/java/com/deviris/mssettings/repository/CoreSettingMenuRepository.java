package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.CoreSettingMenu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CoreSettingMenuRepository extends JpaRepository<CoreSettingMenu, Long> {

	List<CoreSettingMenu> findByTenantId(Long tenantId);

	List<CoreSettingMenu> findByTenantIdIsNull();
}
