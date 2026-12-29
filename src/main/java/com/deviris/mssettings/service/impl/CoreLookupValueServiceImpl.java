package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.dto.LookupTypeResponse;
import com.deviris.mssettings.dto.LookupTypeWriteRequest;
import com.deviris.mssettings.dto.LookupTypesResponse;
import com.deviris.mssettings.dto.LookupValueResponse;
import com.deviris.mssettings.dto.LookupValueWriteRequest;
import com.deviris.mssettings.dto.LookupValuesResponse;
import com.deviris.mssettings.entity.CoreLookupValue;
import com.deviris.mssettings.entity.CoreSettingMenu;
import com.deviris.mssettings.exception.ForbiddenException;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.CoreLookupValueRepository;
import com.deviris.mssettings.repository.LookupTypeAggregate;
import com.deviris.mssettings.service.CoreLookupValueService;
import com.deviris.mssettings.service.CurrentUserService;
import com.deviris.mssettings.service.MenuCatalogService;
import com.deviris.mssettings.service.RoleAccessService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class CoreLookupValueServiceImpl implements CoreLookupValueService {

	@Autowired
	private CoreLookupValueRepository repository;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private RoleAccessService roleAccessService;

	@Autowired
	private CurrentUserService currentUserService;

	@Autowired
	private MenuCatalogService menuCatalogService;

	@Override
	@Transactional(readOnly = true)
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
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		PageRequest pageable = PageRequest.of(page - 1, size, Sort.by("lookupValueId").ascending());
		Page<CoreLookupValue> result;
		if (StringUtils.hasText(search)) {
			result = repository.findVisibleByLookupTypeAndSearch(type, tenantId, search.trim(), pageable);
		} else {
			result = repository.findVisibleByLookupType(type, tenantId, pageable);
		}
		Set<String> requestedFields = parseFields(fields);
		List<LookupValueResponse> rows = result.getContent().stream()
				.map(this::toValueResponse)
				.collect(Collectors.toList());
		List<?> data = requestedFields.isEmpty()
				? rows
				: rows.stream().map(row -> toMap(row, requestedFields)).collect(Collectors.toList());

		LookupValuesResponse response = new LookupValuesResponse(
				type,
				page,
				size,
				result.getTotalElements(),
				result.getTotalPages(),
				data);
		repository.summarizeTypes(tenantId).stream()
				.filter(row -> type.equalsIgnoreCase(row.getLookupType()))
				.findFirst()
				.map(this::toTypeResponse)
				.ifPresent(info -> {
					response.setLookupType(info.getLookupType());
					response.setLookupName(info.getLookupName());
					response.setPurpose(info.getPurpose());
					response.setEditable(info.isEditable());
					response.setValueCount(info.getValueCount());
				});
		if (!StringUtils.hasText(response.getLookupName())) {
			response.setLookupName(type);
			response.setPurpose(type);
			response.setEditable(true);
		}
		return response;
	}

	@Override
	@Transactional(readOnly = true)
	public LookupTypesResponse listTypes(String search, int page, int size) {
		if (page < 1) {
			throw new InvalidRequestException("Query param page must be >= 1");
		}
		if (size < 1) {
			throw new InvalidRequestException("Query param size must be >= 1");
		}

		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		List<LookupTypeResponse> all = repository.summarizeTypes(tenantId).stream()
				.map(this::toTypeResponse)
				.filter(row -> matchesTypeSearch(row, search))
				.collect(Collectors.toList());

		int from = Math.min((page - 1) * size, all.size());
		int to = Math.min(from + size, all.size());
		List<LookupTypeResponse> pageRows = new ArrayList<>(all.subList(from, to));
		int totalPages = all.isEmpty() ? 0 : (int) Math.ceil(all.size() / (double) size);
		return new LookupTypesResponse(page, size, all.size(), totalPages, pageRows);
	}

	@Override
	@Transactional(readOnly = true)
	public LookupTypeResponse getType(String lookupType) {
		if (!StringUtils.hasText(lookupType)) {
			throw new InvalidRequestException("Lookup type is required.");
		}
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		return repository.summarizeTypes(tenantId).stream()
				.filter(row -> lookupType.trim().equalsIgnoreCase(row.getLookupType()))
				.findFirst()
				.map(this::toTypeResponse)
				.orElseThrow(() -> new ResourceNotFoundException("Lookup type was not found."));
	}

	@Override
	public LookupTypeResponse createType(LookupTypeWriteRequest request) {
		requireManageWriteAccess();
		if (request == null) {
			throw new InvalidRequestException("Please check the form and try again.");
		}
		requireText("Lookup Type", request.getLookupType(), 50);
		requireMax("Lookup Name", request.getLookupName(), 240);
		requireMax("Purpose", request.getPurpose(), 240);
		requireMax("Language", request.getLanguage(), 30);

		String type = request.getLookupType().trim();
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		if (!repository.findVisibleRowsByLookupType(type, tenantId).isEmpty()) {
			throw new InvalidRequestException("This lookup type already exists.");
		}

		String lookupName = StringUtils.hasText(request.getLookupName()) ? request.getLookupName().trim() : type;
		String purpose = StringUtils.hasText(request.getPurpose()) ? request.getPurpose().trim() : lookupName;
		String language = StringUtils.hasText(request.getLanguage()) ? request.getLanguage().trim() : "US";
		String meaning = lookupName.length() > 80 ? lookupName.substring(0, 80) : lookupName;

		CoreLookupValue header = new CoreLookupValue();
		header.setLookupType(type);
		header.setLookupTypeDesc(lookupName);
		header.setLookupTypePurpose(purpose);
		header.setLookupCode(CoreLookupValue.TYPE_HEADER_CODE);
		header.setMeaning(meaning);
		header.setDescription(purpose);
		header.setLanguage(language);
		header.setEnabledFlag("N");
		header.setEditableFlag("Y");
		header.setTenantId(tenantId);
		header.setSourceLang(language.length() > 4 ? language.substring(0, 4) : language);

		Long userId = currentUserService.requireCurrentUserId();
		LocalDateTime now = LocalDateTime.now();
		header.setCreatedBy(userId);
		header.setCreationDate(now);
		header.setLastUpdatedBy(userId);
		header.setLastUpdateDate(now);
		repository.save(header);
		return new LookupTypeResponse(type, lookupName, purpose, true, 0);
	}

	@Override
	@Transactional(readOnly = true)
	public LookupValueResponse getValue(Long lookupValueId) {
		return toValueResponse(requireValue(lookupValueId));
	}

	@Override
	public LookupValueResponse createValue(LookupValueWriteRequest request) {
		requireManageWriteAccess();
		validateWrite(request, true);

		String type = request.getLookupType().trim();
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		List<CoreLookupValue> existingTypeRows = repository.findVisibleRowsByLookupType(type, tenantId);
		if (existingTypeRows.isEmpty()) {
			throw new ResourceNotFoundException("Lookup type was not found.");
		}
		LookupTypeResponse typeInfo = getType(type);
		if (!typeInfo.isEditable()) {
			throw new ForbiddenException("This lookup type cannot be edited.");
		}

		String language = request.getLanguage().trim();
		if (repository.countDuplicateCode(type, request.getLookupCode().trim(), language, tenantId, null) > 0) {
			throw new InvalidRequestException("This lookup code is already used for this type.");
		}

		CoreLookupValue template = existingTypeRows.get(0);
		CoreLookupValue row = new CoreLookupValue();
		applyWrite(row, request);
		row.setLookupType(template.getLookupType());
		row.setLookupTypeDesc(template.getLookupTypeDesc());
		row.setLookupTypePurpose(template.getLookupTypePurpose());
		row.setEditableFlag(template.getEditableFlag());
		row.setTenantId(tenantId != null ? tenantId : template.getTenantId());
		row.setOrgId(template.getOrgId());

		Long userId = currentUserService.requireCurrentUserId();
		LocalDateTime now = LocalDateTime.now();
		row.setCreatedBy(userId);
		row.setCreationDate(now);
		row.setLastUpdatedBy(userId);
		row.setLastUpdateDate(now);
		if (!StringUtils.hasText(row.getSourceLang())) {
			row.setSourceLang(language.length() > 4 ? language.substring(0, 4) : language);
		}
		return toValueResponse(repository.save(row));
	}

	@Override
	public LookupValueResponse updateValue(Long lookupValueId, LookupValueWriteRequest request) {
		requireManageWriteAccess();
		validateWrite(request, false);

		CoreLookupValue existing = requireValue(lookupValueId);
		if (CoreLookupValue.TYPE_HEADER_CODE.equals(existing.getLookupCode())) {
			throw new ResourceNotFoundException("Lookup value was not found.");
		}
		LookupTypeResponse typeInfo = getType(existing.getLookupType());
		if (!typeInfo.isEditable()) {
			throw new ForbiddenException("This lookup type cannot be edited.");
		}

		String language = StringUtils.hasText(request.getLanguage())
				? request.getLanguage().trim()
				: existing.getLanguage();
		String lookupCode = StringUtils.hasText(request.getLookupCode())
				? request.getLookupCode().trim()
				: existing.getLookupCode();
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		if (repository.countDuplicateCode(existing.getLookupType(), lookupCode, language, tenantId, lookupValueId) > 0) {
			throw new InvalidRequestException("This lookup code is already used for this type.");
		}

		applyWrite(existing, request);
		existing.setLookupType(typeInfo.getLookupType());
		existing.setLastUpdatedBy(currentUserService.requireCurrentUserId());
		existing.setLastUpdateDate(LocalDateTime.now());
		return toValueResponse(repository.save(existing));
	}

	private CoreLookupValue requireValue(Long lookupValueId) {
		if (lookupValueId == null) {
			throw new InvalidRequestException("Lookup value id is required.");
		}
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		CoreLookupValue row = repository.findVisibleById(lookupValueId, tenantId)
				.orElseThrow(() -> new ResourceNotFoundException("Lookup value was not found."));
		if (CoreLookupValue.TYPE_HEADER_CODE.equals(row.getLookupCode())) {
			throw new ResourceNotFoundException("Lookup value was not found.");
		}
		return row;
	}

	private void requireManageWriteAccess() {
		currentUserService.requireCurrentUser();
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		CoreSettingMenu menu = findCoreLookupMenu(menuCatalogService.menusForTenant(tenantId));
		if (menu == null || !StringUtils.hasText(menu.getPerName())) {
			return;
		}
		if (!roleAccessService.currentUserHasPermission(menu.getPerName())) {
			throw new ForbiddenException("You do not have permission to manage lookups.");
		}
		if (roleAccessService.currentUserPermissionIsReadOnly(menu.getPerName())) {
			throw new ForbiddenException("Your role can view lookups but cannot change them.");
		}
	}

	static CoreSettingMenu findCoreLookupMenu(List<CoreSettingMenu> menus) {
		if (menus == null) {
			return null;
		}
		CoreSettingMenu fallback = null;
		for (CoreSettingMenu menu : menus) {
			if (menu == null || !StringUtils.hasText(menu.getUiName())) {
				continue;
			}
			String normalized = normalizeName(menu.getUiName());
			if (normalized.contains("CORE") && normalized.contains("LOOKUP")) {
				return menu;
			}
			if (fallback == null && (normalized.equals("LOOKUP")
					|| normalized.equals("LOOKUPS")
					|| normalized.equals("MANAGELOOKUPS")
					|| normalized.equals("MANAGELOOKUP"))) {
				fallback = menu;
			}
		}
		return fallback;
	}

	private void validateWrite(LookupValueWriteRequest request, boolean creating) {
		if (request == null) {
			throw new InvalidRequestException("Please check the form and try again.");
		}
		if (creating && !StringUtils.hasText(request.getLookupType())) {
			throw new InvalidRequestException("Lookup type is required.");
		}
		requireText("Lookup Code", request.getLookupCode(), 50);
		if (CoreLookupValue.TYPE_HEADER_CODE.equalsIgnoreCase(request.getLookupCode().trim())) {
			throw new InvalidRequestException("This lookup code is reserved.");
		}
		requireText("Meaning", request.getMeaning(), 80);
		requireText("Description", request.getDescription(), 240);
		requireText("Language", request.getLanguage(), 30);
		requireMax("Attribute1", request.getAttribute1(), 3000);
		requireMax("Attribute2", request.getAttribute2(), 150);
		requireMax("Attribute3", request.getAttribute3(), 150);
		requireMax("Attribute4", request.getAttribute4(), 150);
		requireMax("Attribute5", request.getAttribute5(), 150);
		requireMax("Attribute6", request.getAttribute6(), 150);
		requireMax("Attribute7", request.getAttribute7(), 150);
		requireMax("Attribute8", request.getAttribute8(), 150);
		requireMax("Attribute9", request.getAttribute9(), 150);
		requireMax("Attribute10", request.getAttribute10(), 150);
	}

	private void applyWrite(CoreLookupValue row, LookupValueWriteRequest request) {
		if (StringUtils.hasText(request.getLookupCode())) {
			row.setLookupCode(request.getLookupCode().trim());
		}
		if (StringUtils.hasText(request.getMeaning())) {
			row.setMeaning(request.getMeaning().trim());
		}
		if (StringUtils.hasText(request.getDescription())) {
			row.setDescription(request.getDescription().trim());
		}
		row.setEnabledFlag(toFlag(request.getEnabledFlag(), true));
		if (StringUtils.hasText(request.getLanguage())) {
			row.setLanguage(request.getLanguage().trim());
		}
		row.setAttribute1(trimToNull(request.getAttribute1()));
		row.setAttribute2(trimToNull(request.getAttribute2()));
		row.setAttribute3(trimToNull(request.getAttribute3()));
		row.setAttribute4(trimToNull(request.getAttribute4()));
		row.setAttribute5(trimToNull(request.getAttribute5()));
		row.setAttribute6(trimToNull(request.getAttribute6()));
		row.setAttribute7(trimToNull(request.getAttribute7()));
		row.setAttribute8(trimToNull(request.getAttribute8()));
		row.setAttribute9(trimToNull(request.getAttribute9()));
		row.setAttribute10(trimToNull(request.getAttribute10()));
		if (request.getStartDateActive() != null) {
			row.setStartDateActive(request.getStartDateActive());
		}
		if (request.getEndDateActive() != null) {
			row.setEndDateActive(request.getEndDateActive());
		}
	}

	private LookupTypeResponse toTypeResponse(LookupTypeAggregate row) {
		String lookupType = row.getLookupType();
		String lookupName = StringUtils.hasText(row.getLookupName()) ? row.getLookupName() : lookupType;
		String purpose = StringUtils.hasText(row.getPurpose()) ? row.getPurpose() : lookupName;
		boolean editable = isYes(row.getEditableFlag()) || !StringUtils.hasText(row.getEditableFlag());
		long count = row.getValueCount() == null ? 0 : row.getValueCount();
		return new LookupTypeResponse(lookupType, lookupName, purpose, editable, count);
	}

	private static boolean matchesTypeSearch(LookupTypeResponse row, String search) {
		if (!StringUtils.hasText(search)) {
			return true;
		}
		String query = search.trim().toLowerCase(Locale.ROOT);
		return contains(row.getLookupType(), query)
				|| contains(row.getLookupName(), query)
				|| contains(row.getPurpose(), query);
	}

	private static boolean contains(String value, String query) {
		return value != null && value.toLowerCase(Locale.ROOT).contains(query);
	}

	private LookupValueResponse toValueResponse(CoreLookupValue row) {
		LookupValueResponse response = new LookupValueResponse();
		response.setLookupValueId(row.getLookupValueId());
		response.setLookupType(row.getLookupType());
		response.setLookupCode(row.getLookupCode());
		response.setMeaning(row.getMeaning());
		response.setDescription(row.getDescription());
		response.setEnabledFlag(row.getEnabledFlag());
		response.setEditableFlag(row.getEditableFlag());
		response.setStartDateActive(row.getStartDateActive());
		response.setEndDateActive(row.getEndDateActive());
		response.setLanguage(row.getLanguage());
		response.setAttribute1(row.getAttribute1());
		response.setAttribute2(row.getAttribute2());
		response.setAttribute3(row.getAttribute3());
		response.setAttribute4(row.getAttribute4());
		response.setAttribute5(row.getAttribute5());
		response.setAttribute6(row.getAttribute6());
		response.setAttribute7(row.getAttribute7());
		response.setAttribute8(row.getAttribute8());
		response.setAttribute9(row.getAttribute9());
		response.setAttribute10(row.getAttribute10());
		return response;
	}

	private Map<String, Object> toMap(LookupValueResponse row, Set<String> requestedFields) {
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

	private static String normalizeName(String value) {
		return value == null ? "" : value.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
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

	private static void requireText(String label, String value, int max) {
		if (!StringUtils.hasText(value)) {
			throw new InvalidRequestException(label + " is required.");
		}
		requireMax(label, value, max);
	}

	private static void requireMax(String label, String value, int max) {
		if (value != null && value.length() > max) {
			throw new InvalidRequestException(label + " cannot be longer than " + max + " characters.");
		}
	}

	private static String toFlag(String value, boolean defaultYes) {
		if (!StringUtils.hasText(value)) {
			return defaultYes ? "Y" : "N";
		}
		String normalized = value.trim();
		if ("Y".equalsIgnoreCase(normalized) || "YES".equalsIgnoreCase(normalized)
				|| "TRUE".equalsIgnoreCase(normalized) || "1".equals(normalized)) {
			return "Y";
		}
		return "N";
	}

	private static boolean isYes(String value) {
		return StringUtils.hasText(value) && ("Y".equalsIgnoreCase(value.trim())
				|| "YES".equalsIgnoreCase(value.trim())
				|| "TRUE".equalsIgnoreCase(value.trim())
				|| "1".equals(value.trim()));
	}

	private static String trimToNull(String value) {
		if (!StringUtils.hasText(value)) {
			return null;
		}
		return value.trim();
	}
}
