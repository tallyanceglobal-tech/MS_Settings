package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.BusinessUnit;

import java.util.List;

public interface BusinessUnitService {

	List<BusinessUnit> list(String search);

	BusinessUnit getByOrgId(Long orgId);

	BusinessUnit create(BusinessUnit request);

	BusinessUnit update(Long orgId, BusinessUnit request);
}
