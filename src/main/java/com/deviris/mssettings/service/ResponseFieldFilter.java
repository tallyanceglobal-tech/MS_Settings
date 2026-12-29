package com.deviris.mssettings.service;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Optional GET projection: {@code fields=username,email} keeps only those keys.
 */
@Component
public class ResponseFieldFilter {

	private final ObjectMapper objectMapper;

	public ResponseFieldFilter(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	public boolean isRequested(String fields) {
		return !parse(fields).isEmpty();
	}

	public List<String> parse(String fields) {
		if (!StringUtils.hasText(fields)) {
			return List.of();
		}
		LinkedHashSet<String> names = new LinkedHashSet<>();
		for (String part : fields.split(",")) {
			if (StringUtils.hasText(part)) {
				names.add(part.trim());
			}
		}
		return List.copyOf(names);
	}

	public Object apply(Object body, String fields) {
		List<String> requested = parse(fields);
		if (requested.isEmpty() || body == null) {
			return body;
		}
		if (body instanceof List<?> list) {
			if (list.isEmpty()) {
				return List.of();
			}
			List<Map<String, Object>> maps = new ArrayList<>();
			Set<String> known = new LinkedHashSet<>();
			for (Object item : list) {
				Map<String, Object> map = toMap(item);
				maps.add(map);
				known.addAll(publicKeys(map));
			}
			validateKnown(requested, known);
			List<Map<String, Object>> projected = new ArrayList<>();
			for (Map<String, Object> map : maps) {
				projected.add(project(map, requested));
			}
			return projected;
		}
		Map<String, Object> map = toMap(body);
		validateKnown(requested, publicKeys(map));
		return project(map, requested);
	}

	public void validateKnown(List<String> requested, Set<String> knownNames) {
		for (String field : requested) {
			if (findKnown(knownNames, field) == null) {
				throw new InvalidRequestException("The field '" + field + "' is not available.");
			}
		}
	}

	public Map<String, Object> project(Map<String, Object> source, List<String> requested) {
		Map<String, Object> filtered = new LinkedHashMap<>();
		if (source == null) {
			return filtered;
		}
		for (String field : requested) {
			String matched = findKey(source, field);
			if (matched == null || EntityFieldRules.isSecretName(matched)) {
				continue;
			}
			filtered.put(matched, source.get(matched));
		}
		return filtered;
	}

	public String findKnown(Set<String> knownNames, String requested) {
		if (knownNames == null || requested == null) {
			return null;
		}
		for (String known : knownNames) {
			if (known != null && normalize(known).equals(normalize(requested))) {
				return known;
			}
		}
		return null;
	}

	@SuppressWarnings("unchecked")
	public Map<String, Object> toMap(Object body) {
		if (body instanceof Map<?, ?> map) {
			Map<String, Object> copy = new LinkedHashMap<>();
			for (Map.Entry<?, ?> entry : map.entrySet()) {
				if (entry.getKey() != null) {
					copy.put(String.valueOf(entry.getKey()), entry.getValue());
				}
			}
			return copy;
		}
		return objectMapper.convertValue(body, Map.class);
	}

	private Set<String> publicKeys(Map<String, Object> map) {
		Set<String> keys = new LinkedHashSet<>();
		for (String key : map.keySet()) {
			if (!EntityFieldRules.isSecretName(key)) {
				keys.add(key);
			}
		}
		return keys;
	}

	private static String findKey(Map<String, Object> source, String requested) {
		if (source.containsKey(requested)) {
			return requested;
		}
		String normalized = normalize(requested);
		for (String key : source.keySet()) {
			if (normalize(key).equals(normalized)) {
				return key;
			}
		}
		return null;
	}

	private static String normalize(String value) {
		return value == null ? "" : value.replace("_", "").toLowerCase(Locale.ROOT);
	}
}
