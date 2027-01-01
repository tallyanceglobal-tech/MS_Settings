package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.impl.ProductionSetup.ModuleSetup;
import com.deviris.mssettings.service.impl.ReportSupport.Header;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static com.deviris.mssettings.service.impl.ProductionFormulas.num;
import static com.deviris.mssettings.service.impl.ReportSupport.HUNDRED;
import static com.deviris.mssettings.service.impl.ReportSupport.r3;
import static com.deviris.mssettings.service.impl.ReportSupport.text;
import static com.deviris.mssettings.service.impl.ReportSupport.tonnes;

@Service
public class MaterialReports {

	static final String REQUIREMENT = "MATERIAL_REQUIREMENT";
	static final String RECONCILIATION = "MATERIAL_RECONCILIATION";

	private final ReportSupport support;

	public MaterialReports(ReportSupport support) {
		this.support = support;
	}

	private static final class Section {
		String name;
		String materialCode = "";
		BigDecimal drawing = BigDecimal.ZERO;
		BigDecimal received = BigDecimal.ZERO;
		BigDecimal transferred = BigDecimal.ZERO;
		BigDecimal previous = BigDecimal.ZERO;
		BigDecimal present = BigDecimal.ZERO;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> requirement(Long orderId) {
		Long tenantId = support.tenant();
		Header header = single(tenantId, orderId);
		Map<String, Object> setup = support.lookupRow(ReportFilters.CATALOG, REQUIREMENT, tenantId);
		String receipts = receiptTable(setup);
		ModuleSetup fab = support.fabricationModule(tenantId);
		List<String> tables = new ArrayList<>();
		if (fab != null) {
			tables.add(fab.sourceTable());
		}
		if (receipts != null) {
			tables.add(receipts);
		}
		String request = orderId + "|" + receipts + "|" + header.visibleScrap() + "|" + header.invisibleScrap() + "|"
				+ text(setup.get("attribute5")) + "|" + text(setup.get("attribute6")) + "|" + text(setup.get("attribute7"));
		return support.report(tenantId, "material-requirement", request, List.of(header.orderId()), tables,
				() -> buildRequirement(tenantId, header, fab, receipts, setup));
	}

	private Map<String, Object> buildRequirement(Long tenantId, Header header, ModuleSetup fab, String receipts,
			Map<String, Object> setup) {
		Map<String, Section> sections = new TreeMap<>(ReportSupport::compareNatural);
		if (fab != null && support.usable(fab.sourceTable(), "session_name", "total_item_weight", "marked_qty", "order_id", "tenant_id")) {
			for (Map<String, Object> row : support.jdbc().queryForList(
					"SELECT session_name AS s, SUM(total_item_weight * marked_qty) AS w FROM "
							+ TableSchemaService.quote(fab.sourceTable())
							+ " WHERE tenant_id = ? AND order_id = ? GROUP BY session_name",
					tenantId, header.orderId())) {
				section(sections, row.get("s")).drawing = r3(tonnes(num(row.get("w"))));
			}
		}
		List<String> receiptWords = ReportSupport.words(setup.get("attribute5"));
		List<String> transferWords = ReportSupport.words(setup.get("attribute6"));
		List<String> kgUoms = ReportSupport.words(setup.get("attribute7"));
		if (receipts != null && !receiptWords.isEmpty()
				&& support.usable(receipts, "section", "receipt_type", "uom", "qty", "order_id", "tenant_id")) {
			Map<String, BigDecimal> net = new LinkedHashMap<>();
			for (Map<String, Object> row : support.jdbc().queryForList(
					"SELECT section AS s, LOWER(COALESCE(receipt_type, '')) AS rt, LOWER(COALESCE(uom, '')) AS u,"
							+ " SUM(COALESCE(qty, 0)) AS q FROM " + TableSchemaService.quote(receipts)
							+ " WHERE tenant_id = ? AND order_id = ? GROUP BY section, LOWER(COALESCE(receipt_type, '')),"
							+ " LOWER(COALESCE(uom, ''))",
					tenantId, header.orderId())) {
				String type = text(row.get("rt"));
				BigDecimal value = num(row.get("q"));
				if (kgUoms.contains(text(row.get("u")))) {
					value = tonnes(value);
				}
				String name = section(sections, row.get("s")).name;
				if (matches(type, receiptWords)) {
					net.merge(name, value, BigDecimal::add);
				} else if (matches(type, transferWords)) {
					net.merge(name, value.negate(), BigDecimal::add);
				}
			}
			net.forEach((name, value) -> sections.get(name).received = r3(value));
		} else if (receipts != null && support.usable(receipts, "section", "qty", "order_id", "tenant_id")) {
			for (Map<String, Object> row : support.jdbc().queryForList(
					"SELECT section AS s, SUM(qty) AS q FROM " + TableSchemaService.quote(receipts)
							+ " WHERE tenant_id = ? AND order_id = ? GROUP BY section",
					tenantId, header.orderId())) {
				section(sections, row.get("s")).received = r3(tonnes(num(row.get("q"))));
			}
		}
		BigDecimal visible = header.visibleScrap().divide(HUNDRED);
		BigDecimal invisible = header.invisibleScrap().divide(HUNDRED);
		List<Map<String, Object>> rows = new ArrayList<>();
		BigDecimal drawingTotal = BigDecimal.ZERO;
		BigDecimal receivedTotal = BigDecimal.ZERO;
		int index = 1;
		for (Section section : sections.values()) {
			if (!StringUtils.hasText(section.name) && section.drawing.signum() == 0 && section.received.signum() == 0) {
				continue;
			}
			BigDecimal vis = r3(section.drawing.multiply(visible));
			BigDecimal invis = r3(section.drawing.multiply(invisible));
			BigDecimal total = r3(section.drawing.add(vis).add(invis));
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("slNo", index++);
			row.put("sectionName", section.name);
			row.put("totalDrawingWeight", section.drawing);
			row.put("scrapVisible", vis);
			row.put("scrapInvisible", invis);
			row.put("totalRequirement", total);
			row.put("netReceived", section.received);
			row.put("balanceRequirement", r3(total.subtract(section.received)));
			rows.add(row);
			drawingTotal = drawingTotal.add(section.drawing);
			receivedTotal = receivedTotal.add(section.received);
		}
		drawingTotal = r3(drawingTotal);
		BigDecimal visTotal = r3(drawingTotal.multiply(visible));
		BigDecimal invisTotal = r3(drawingTotal.multiply(invisible));
		BigDecimal requirementTotal = r3(drawingTotal.add(visTotal).add(invisTotal));
		Map<String, Object> totals = new LinkedHashMap<>();
		totals.put("totalDrawingWeight", drawingTotal);
		totals.put("scrapVisible", visTotal);
		totals.put("scrapInvisible", invisTotal);
		totals.put("totalRequirement", requirementTotal);
		totals.put("netReceived", r3(receivedTotal));
		totals.put("balanceRequirement", r3(requirementTotal.subtract(receivedTotal)));
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("visibleScrapPercent", header.visibleScrap());
		result.put("invisibleScrapPercent", header.invisibleScrap());
		result.put("receiptsReady", receipts != null && support.tableExists(receipts));
		result.put("rows", rows);
		result.put("totals", totals);
		return result;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> reconciliation(Long orderId, String raNo) {
		Long tenantId = support.tenant();
		Header header = single(tenantId, orderId);
		if (!StringUtils.hasText(raNo)) {
			throw new InvalidRequestException("Choose an RA No.");
		}
		String ra = raNo.trim();
		Map<String, Object> setup = support.lookupRow(ReportFilters.CATALOG, RECONCILIATION, tenantId);
		String receipts = receiptTable(setup);
		ModuleSetup fab = support.fabricationModule(tenantId);
		List<String> tables = new ArrayList<>();
		if (fab != null) {
			tables.add(fab.productionTable());
		}
		if (receipts != null) {
			tables.add(receipts);
		}
		String request = orderId + "|" + ra + "|" + setup + "|" + header.visibleScrap() + "|" + header.invisibleScrap();
		return support.report(tenantId, "material-reconciliation", request, List.of(header.orderId()), tables,
				() -> buildReconciliation(tenantId, header, ra, fab, receipts, setup));
	}

	private Map<String, Object> buildReconciliation(Long tenantId, Header header, String ra, ModuleSetup fab, String receipts,
			Map<String, Object> setup) {
		Map<String, Section> sections = new TreeMap<>(ReportSupport::compareNatural);
		List<String> receiptWords = ReportSupport.words(setup.get("attribute5"));
		List<String> transferWords = ReportSupport.words(setup.get("attribute6"));
		List<String> kgUoms = ReportSupport.words(setup.get("attribute7"));
		if (receipts != null && support.usable(receipts, "section", "section_code", "material_code", "receipt_type", "uom",
				"qty", "total_weight", "order_id", "tenant_id")) {
			Map<String, BigDecimal[]> sums = new LinkedHashMap<>();
			for (Map<String, Object> row : support.jdbc().queryForList(
					"SELECT COALESCE(section, section_code) AS s, MAX(material_code) AS mc, LOWER(COALESCE(receipt_type, '')) AS rt,"
							+ " LOWER(COALESCE(uom, '')) AS u, SUM(COALESCE(qty, total_weight, 0)) AS v FROM "
							+ TableSchemaService.quote(receipts)
							+ " WHERE tenant_id = ? AND order_id = ? GROUP BY COALESCE(section, section_code),"
							+ " LOWER(COALESCE(receipt_type, '')), LOWER(COALESCE(uom, ''))",
					tenantId, header.orderId())) {
				Section section = section(sections, row.get("s"));
				String code = text(row.get("mc"));
				if (StringUtils.hasText(code) && code.compareTo(section.materialCode) > 0) {
					section.materialCode = code;
				}
				String type = text(row.get("rt"));
				BigDecimal value = num(row.get("v"));
				if (kgUoms.contains(text(row.get("u")))) {
					value = tonnes(value);
				}
				BigDecimal[] sum = sums.computeIfAbsent(section.name, k -> new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO });
				if (matches(type, receiptWords)) {
					sum[0] = sum[0].add(value);
				} else if (matches(type, transferWords)) {
					sum[1] = sum[1].add(value);
				}
			}
			sums.forEach((name, sum) -> {
				Section section = sections.get(name);
				section.received = r3(sum[0]);
				section.transferred = r3(sum[1]);
			});
		}
		Long current = ReportSupport.raNumber(ra);
		if (fab != null && support.usable(fab.productionTable(), "session_name", "ra_no", "total_item_weight", "session_weight",
				"marked_qty", "order_id", "tenant_id")) {
			Map<String, BigDecimal[]> sums = new LinkedHashMap<>();
			for (Map<String, Object> row : support.jdbc().queryForList(
					"SELECT session_name AS s, TRIM(ra_no) AS ra, SUM(COALESCE(total_item_weight, session_weight, 0)"
							+ " * COALESCE(marked_qty, 0)) AS v FROM " + TableSchemaService.quote(fab.productionTable())
							+ " WHERE tenant_id = ? AND order_id = ? AND marked_qty > 0"
							+ " AND (total_item_weight IS NOT NULL OR session_weight IS NOT NULL)"
							+ " AND COALESCE(TRIM(ra_no), '') <> '' GROUP BY session_name, TRIM(ra_no)",
					tenantId, header.orderId())) {
				Section section = section(sections, row.get("s"));
				String rowRa = text(row.get("ra"));
				Long number = ReportSupport.raNumber(rowRa);
				BigDecimal[] sum = sums.computeIfAbsent(section.name, k -> new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO });
				BigDecimal value = num(row.get("v"));
				if (rowRa.equalsIgnoreCase(ra)) {
					sum[1] = sum[1].add(value);
				} else if (current != null && number != null && number < current) {
					sum[0] = sum[0].add(value);
				}
			}
			sums.forEach((name, sum) -> {
				Section section = sections.get(name);
				section.previous = r3(tonnes(sum[0]));
				section.present = r3(tonnes(sum[1]));
			});
		}
		BigDecimal visible = header.visibleScrap().divide(HUNDRED);
		BigDecimal invisible = header.invisibleScrap().divide(HUNDRED);
		String[] keys = { "totalReceived", "totalTransferred", "totalNet", "previousConsumption", "presentConsumption",
				"cumulativeConsumption", "visibleScrap", "invisibleScrap", "totalConsumption", "balanceQty" };
		Map<String, BigDecimal> totals = new LinkedHashMap<>();
		for (String key : keys) {
			totals.put(key, BigDecimal.ZERO);
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		int index = 1;
		for (Section section : sections.values()) {
			BigDecimal net = r3(section.received.subtract(section.transferred));
			BigDecimal cumulative = section.previous.add(section.present);
			BigDecimal vis = cumulative.multiply(visible);
			BigDecimal invis = cumulative.multiply(invisible);
			BigDecimal consumption = cumulative.add(vis).add(invis);
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("slNo", index++);
			row.put("sectionName", section.name);
			row.put("materialCode", StringUtils.hasText(section.materialCode) ? section.materialCode : "-");
			row.put("totalReceived", section.received);
			row.put("totalTransferred", section.transferred);
			row.put("totalNet", net);
			row.put("previousConsumption", section.previous);
			row.put("presentConsumption", section.present);
			row.put("cumulativeConsumption", r3(cumulative));
			row.put("visibleScrap", r3(vis));
			row.put("invisibleScrap", r3(invis));
			row.put("totalConsumption", r3(consumption));
			row.put("balanceQty", r3(section.received.subtract(section.transferred).subtract(consumption)));
			rows.add(row);
			for (String key : keys) {
				totals.merge(key, num(row.get(key)), BigDecimal::add);
			}
		}
		Map<String, Object> totalOut = new LinkedHashMap<>();
		totals.forEach((key, value) -> totalOut.put(key, r3(value)));
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("visibleScrapPercent", header.visibleScrap());
		result.put("invisibleScrapPercent", header.invisibleScrap());
		result.put("receiptsReady", receipts != null && support.tableExists(receipts));
		result.put("rows", rows);
		result.put("totals", totalOut);
		return result;
	}

	private Header single(Long tenantId, Long orderId) {
		if (orderId == null) {
			throw new InvalidRequestException("Select a work order.");
		}
		return support.requireHeaders(tenantId, List.of(orderId)).values().iterator().next();
	}

	private String receiptTable(Map<String, Object> setup) {
		String table = text(setup.get("attribute4"));
		if (!StringUtils.hasText(table)) {
			return null;
		}
		TableSchemaService.requireIdentifier(table, "table");
		return table.toLowerCase(Locale.ROOT);
	}

	private static boolean matches(String type, List<String> words) {
		for (String word : words) {
			if (type.contains(word)) {
				return true;
			}
		}
		return false;
	}

	private static Section section(Map<String, Section> sections, Object raw) {
		String name = text(raw);
		return sections.computeIfAbsent(name, key -> {
			Section section = new Section();
			section.name = key;
			return section;
		});
	}
}
