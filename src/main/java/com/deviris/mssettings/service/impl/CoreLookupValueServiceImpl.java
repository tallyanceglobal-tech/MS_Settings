package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.dto.LookupValuesResponse;
import com.deviris.mssettings.entity.CoreLookupValue;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.repository.CoreLookupValueRepository;
import com.deviris.mssettings.service.CoreLookupValueService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CoreLookupValueServiceImpl implements CoreLookupValueService {

	@Autowired
	private CoreLookupValueRepository repository;

	@Autowired
	private ObjectMapper objectMapper;

	@Override
	public LookupValuesResponse getByLookupType(String lookupType, String fields, int page, int size, String search) {
		if (!StringUtils.hasText(lookupType)) {
			throw new InvalidRequestException("Query param lookupType is required");
		}
		if (page < 1) {
			throw new InvalidRequestException("Query param page must be >= 1");
		}
		if (size < 1) {
			throw new InvalidRequestException("Query param size must be >= 1");
		}

		String type = lookupType.trim();
		PageRequest pageable = PageRequest.of(page - 1, size, Sort.by("lookupValueId").ascending());
		Page<CoreLookupValue> result;
		if (StringUtils.hasText(search)) {
			result = repository.findByLookupTypeAndSearch(type, search.trim(), pageable);
		} else {
			result = repository.findByLookupTypeIgnoreCase(type, pageable);
		}
		Set<String> requestedFields = parseFields(fields);

		List<Map<String, Object>> data = result.getContent().stream()
				.map(row -> toMap(row, requestedFields))
				.collect(Collectors.toList());

		return new LookupValuesResponse(
				type,
				page,
				size,
				result.getTotalElements(),
				result.getTotalPages(),
				data);
	}

	private Map<String, Object> toMap(CoreLookupValue row, Set<String> requestedFields) {
		@SuppressWarnings("unchecked")
		Map<String, Object> full = objectMapper.convertValue(row, Map.class);
		if (requestedFields.isEmpty()) {
			return full;
		}

		Map<String, Object> filtered = new LinkedHashMap<>();
		for (String field : requestedFields) {
			String matchedKey = findKey(full, field);
			if (matchedKey == null) {
				throw new InvalidRequestException("Unknown field: " + field);
			}
			filtered.put(matchedKey, full.get(matchedKey));
		}
		return filtered;
	}

	private static String findKey(Map<String, Object> full, String requested) {
		if (full.containsKey(requested)) {
			return requested;
		}
		String normalized = normalize(requested);
		for (String key : full.keySet()) {
			if (normalize(key).equals(normalized)) {
				return key;
			}
		}
		return null;
	}

	private static String normalize(String value) {
		return value == null ? "" : value.replace("_", "").toLowerCase(Locale.ROOT);
	}

	private static Set<String> parseFields(String fields) {
		if (!StringUtils.hasText(fields)) {
			return Set.of();
		}
		Set<String> result = new LinkedHashSet<>();
		Arrays.stream(fields.split(","))
				.map(String::trim)
				.filter(StringUtils::hasText)
				.forEach(result::add);
		return result;
	}
}
