package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.TenantPreference;

import java.util.List;

public interface TenantPreferenceService {

	List<TenantPreference> getAll();

	TenantPreference getByTenantId(Long tenantId);
}
