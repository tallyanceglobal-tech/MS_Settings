package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.CorePermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface CorePermissionRepository extends JpaRepository<CorePermission, Long> {

	List<CorePermission> findByPerIdIn(Collection<Long> perIds);
}
