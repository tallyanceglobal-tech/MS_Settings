package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.TenantPreference;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantPreferenceRepository extends JpaRepository<TenantPreference, Long> {
}
