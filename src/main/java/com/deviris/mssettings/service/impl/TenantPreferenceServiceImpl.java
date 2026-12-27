package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.TenantPreference;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.TenantPreferenceRepository;
import com.deviris.mssettings.service.TenantPreferenceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class TenantPreferenceServiceImpl implements TenantPreferenceService {

	@Autowired
	private TenantPreferenceRepository repository;

	@Override
	public List<TenantPreference> getAll() {
		return repository.findAll();
	}

	@Override
	public TenantPreference getByTenantId(Long tenantId) {
		if (tenantId == null) {
			throw new InvalidRequestException("tenantId is required");
		}
		return repository.findById(tenantId)
				.orElseThrow(() -> new ResourceNotFoundException(
						"Tenant preference not found for tenantId=" + tenantId));
	}
}
