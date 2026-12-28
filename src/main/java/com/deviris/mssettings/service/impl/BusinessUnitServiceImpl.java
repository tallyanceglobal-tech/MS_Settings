package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.BusinessUnit;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.mapper.EntityCopyHelper;
import com.deviris.mssettings.repository.BusinessUnitRepository;
import com.deviris.mssettings.service.BusinessUnitService;
import com.deviris.mssettings.service.RoleAccessService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class BusinessUnitServiceImpl implements BusinessUnitService {

	@Autowired
	private BusinessUnitRepository repository;

	@Autowired
	private RoleAccessService roleAccessService;

	@Override
	@Transactional(readOnly = true)
	public List<BusinessUnit> list(String search) {
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		if (StringUtils.hasText(search)) {
			return repository.searchByTenantIdAndOrgIdOrName(tenantId, search.trim());
		}
		return repository.findByTenantIdOrderByOrgIdAsc(tenantId);
	}

	@Override
	@Transactional(readOnly = true)
	public BusinessUnit getByOrgId(Long orgId) {
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		return repository.findByOrgIdAndTenantId(orgId, tenantId)
				.orElseThrow(() -> new ResourceNotFoundException("Business unit not found for orgId=" + orgId));
	}

	@Override
	public BusinessUnit create(BusinessUnit request) {
		validateForWrite(request);
		request.setOrgId(null);
		request.setId(null);
		request.setTenantId(roleAccessService.resolveTenantIdForCurrentUser());
		LocalDateTime now = LocalDateTime.now();
		if (request.getCreationDate() == null) {
			request.setCreationDate(now);
		}
		request.setLastUpdateDate(now);
		if (request.getCreatedBy() == null) {
			request.setCreatedBy(0L);
		}
		if (request.getLastUpdatedBy() == null) {
			request.setLastUpdatedBy(request.getCreatedBy());
		}
		return repository.save(request);
	}

	@Override
	public BusinessUnit update(Long orgId, BusinessUnit request) {
		BusinessUnit existing = getByOrgId(orgId);
		EntityCopyHelper.copyNonNull(request, existing, "orgId", "id");
		existing.setOrgId(orgId);
		validateForWrite(existing);
		existing.setLastUpdateDate(LocalDateTime.now());
		if (existing.getLastUpdatedBy() == null) {
			existing.setLastUpdatedBy(0L);
		}
		return repository.save(existing);
	}

	private void validateForWrite(BusinessUnit bu) {
		requireMaxLength("name", bu.getName(), 960);
		requireMaxLength("status", bu.getStatus(), 120);
		requireMaxLength("buCode", bu.getBuCode(), 150);
		requireMaxLength("parentCode", bu.getParentCode(), 150);
		requireMaxLength("parentName", bu.getParentName(), 250);
		requireMaxLength("territoryCode", bu.getTerritoryCode(), 150);
		requireMaxLength("calendar", bu.getCalendar(), 25);
		requireMaxLength("taxControl", bu.getTaxControl(), 25);
		requireMaxLength("attributeCategory", bu.getAttributeCategory(), 30);
		requireMaxLength("origSystemReference", bu.getOrigSystemReference(), 150);
		requireMaxLength("origSystemReferenceValue", bu.getOrigSystemReferenceValue(), 150);
	}

	private static void requireMaxLength(String field, String value, int max) {
		if (value != null && value.length() > max) {
			throw new InvalidRequestException(field + " exceeds max length of " + max);
		}
	}
}
