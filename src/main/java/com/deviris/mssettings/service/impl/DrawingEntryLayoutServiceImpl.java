package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.DrawingEntryLayout;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.repository.DrawingEntryLayoutRepository;
import com.deviris.mssettings.service.DrawingEntryLayoutService;
import com.deviris.mssettings.service.RoleAccessService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class DrawingEntryLayoutServiceImpl implements DrawingEntryLayoutService {

	static final String ALL = "ALL";
	private static final java.util.Set<String> ENTRY_SECTIONS = java.util.Set.of("HEADER", "ROW");

	@Autowired
	private DrawingEntryLayoutRepository repository;

	@Autowired
	private RoleAccessService roleAccessService;

	@Override
	public List<DrawingEntryLayout> resolve(String dataModule, String uomKind) {
		if (!StringUtils.hasText(dataModule)) {
			throw new InvalidRequestException("Please choose a data module.");
		}
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		return resolveRows(repository.findForModule(dataModule.trim(), tenantId), uomKind, tenantId).stream()
				.filter(row -> ENTRY_SECTIONS.contains(trim(row.getSection()).toUpperCase(Locale.ROOT)))
				.toList();
	}

	static List<DrawingEntryLayout> resolveRows(List<DrawingEntryLayout> rows, String uomKind, Long tenantId) {
		String kind = StringUtils.hasText(uomKind) ? uomKind.trim().toUpperCase(Locale.ROOT) : ALL;
		Map<String, DrawingEntryLayout> chosen = new LinkedHashMap<>();
		// Rank: tenant row beats a shared (tenant NULL) row; a row for the UOM kind beats an ALL row.
		rows.stream()
				.filter(row -> ALL.equalsIgnoreCase(trim(row.getUomKind())) || kind.equalsIgnoreCase(trim(row.getUomKind())))
				.sorted(Comparator.comparingInt(row -> rank(row, kind, tenantId)))
				.forEach(row -> chosen.put(key(row), row));
		return chosen.values().stream()
				.filter(row -> !"N".equalsIgnoreCase(trim(row.getEnabledFlag())))
				.sorted(Comparator
						.comparingInt((DrawingEntryLayout row) -> "HEADER".equalsIgnoreCase(trim(row.getSection())) ? 0 : 1)
						.thenComparingInt(row -> row.getSeqNo() == null ? Integer.MAX_VALUE : row.getSeqNo()))
				.toList();
	}

	private static int rank(DrawingEntryLayout row, String kind, Long tenantId) {
		int score = 0;
		if (kind.equalsIgnoreCase(trim(row.getUomKind())) && !ALL.equals(kind)) {
			score += 2;
		}
		if (tenantId != null && tenantId.equals(row.getTenantId())) {
			score += 1;
		}
		return score;
	}

	private static String key(DrawingEntryLayout row) {
		return trim(row.getSection()).toUpperCase(Locale.ROOT) + "|" + trim(row.getFieldName()).toLowerCase(Locale.ROOT);
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}
}
