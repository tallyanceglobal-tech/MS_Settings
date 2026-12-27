package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.CoreRolePermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CoreRolePermissionRepository extends JpaRepository<CoreRolePermission, Long> {

	List<CoreRolePermission> findByRoleId(Long roleId);
}
