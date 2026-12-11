package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.BusinessUnit;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.mapper.EntityCopyHelper;
import com.deviris.mssettings.repository.BusinessUnitRepository;
import com.deviris.mssettings.service.BusinessUnitService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class BusinessUnitServiceImpl implements BusinessUnitService {

	@Autowired
	private BusinessUnitRepository repository;

	@Override
	@Transactional(readOnly = true)
	public List<BusinessUnit> getAll() {
		return repository.findAll();
	}

	@Override
	@Transactional(readOnly = true)
	public BusinessUnit getByOrgId(Long orgId) {
		return repository.findById(orgId)
				.orElseThrow(() -> new ResourceNotFoundException("Business unit not found for orgId=" + orgId));
	}

	@Override
	public BusinessUnit create(BusinessUnit request) {
		validateForWrite(request);
		request.setOrgId(null);
		request.setId(null);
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
		requireMaxLength("ledger", bu.getLedger(), 250);
		requireMaxLength("calendar", bu.getCalendar(), 25);
		requireMaxLength("taxControl", bu.getTaxControl(), 25);
		requireMaxLength("billSchStatus", bu.getBillSchStatus(), 150);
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
