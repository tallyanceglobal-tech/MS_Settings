package com.deviris.mssettings.service;

import com.deviris.mssettings.dto.LookupValuesResponse;

public interface CoreLookupValueService {

	LookupValuesResponse getByLookupType(String lookupType, String fields, int page, int size, String search);
}
