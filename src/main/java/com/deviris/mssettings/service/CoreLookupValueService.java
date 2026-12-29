package com.deviris.mssettings.service;

import com.deviris.mssettings.dto.LookupTypeResponse;
import com.deviris.mssettings.dto.LookupTypeWriteRequest;
import com.deviris.mssettings.dto.LookupTypesResponse;
import com.deviris.mssettings.dto.LookupValueResponse;
import com.deviris.mssettings.dto.LookupValueWriteRequest;
import com.deviris.mssettings.dto.LookupValuesResponse;

public interface CoreLookupValueService {

	LookupValuesResponse getByLookupType(String lookupType, String fields, int page, int size, String search);

	LookupTypesResponse listTypes(String search, int page, int size);

	LookupTypeResponse getType(String lookupType);

	LookupTypeResponse createType(LookupTypeWriteRequest request);

	LookupValueResponse getValue(Long lookupValueId);

	LookupValueResponse createValue(LookupValueWriteRequest request);

	LookupValueResponse updateValue(Long lookupValueId, LookupValueWriteRequest request);
}
