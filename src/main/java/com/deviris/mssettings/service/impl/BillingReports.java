package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.impl.ProductionSetup.Column;
import com.deviris.mssettings.service.impl.ProductionSetup.ModuleSetup;
import com.deviris.mssettings.service.impl.ReportSupport.Header;
import com.deviris.mssettings.service.impl.ReportSupport.Line;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.deviris.mssettings.service.impl.ProductionFormulas.num;
import static com.deviris.mssettings.service.impl.ReportSupport.key;
import static com.deviris.mssettings.service.impl.ReportSupport.placeholders;
import static com.deviris.mssettings.service.impl.ReportSupport.r3;
import static com.deviris.mssettings.service.impl.ReportSupport.text;
import static com.deviris.mssettings.service.impl.ReportSupport.tonnes;

@Service
public class BillingReports {

	private static final Set<String> NUMBER_TYPES = Set.of("int", "number", "computed");
	private static final List<String> HEADER_KEYS = List.of("drawingNo", "markNo", "markWeight", "markedQty", "totalMarkedWgt");

	private final ReportSupport support;

	public BillingReports(ReportSupport support) {
		this.support = support;
	}

	private static final class Cell {
		BigDecimal previousQty = BigDecimal.ZERO;
		BigDecimal previousWeight = BigDecimal.ZERO;
		BigDecimal presentQty = BigDecimal.ZERO;
		BigDecimal presentWeight = BigDecimal.ZERO;
		Set<String> ras = new LinkedHashSet<>();
	}

	private static final class Mark {
		String drawing;
		String mark;
		Map<Long, Cell> cells = new LinkedHashMap<>();
	}

	@Transactional(readOnly = true)
	public Map<String, Object> billing(List<Long> orderIds, List<Long> lineIds, String raNo, boolean markTotals) {
		Long tenantId = support.tenant();
		List<Long> ids = new ArrayList<>(support.requireHeaders(tenantId, support.ids(orderIds)).keySet());
		if (!StringUtils.hasText(raNo)) {
			throw new InvalidRequestException("Choose an RA No.");
		}
		List<Line> lines = support.moduleOrdered(support.selectedLines(tenantId, ids, lineIds), tenantId).stream()
				.filter(line -> support.moduleOf(line, tenantId) != null)
				.toList();
		if (lines.isEmpty()) {
			throw new InvalidRequestException("Choose at least one service description.");
		}
		String ra = raNo.trim();
		String request = ids + "|" + lines.stream().map(Line::lineId).toList() + "|" + ra + "|" + markTotals;
		return support.report(tenantId, "billing", request, ids, support.productionTables(tenantId),
				() -> buildBilling(tenantId, ids, lines, ra, markTotals));
	}

	private Map<String, Object> buildBilling(Long tenantId, List<Long> ids, List<Line> lines, String ra, boolean markTotals) {
		Long current = ReportSupport.raNumber(ra);
		Map<String, Mark> marks = new LinkedHashMap<>();
		for (Line line : lines) {
			ModuleSetup module = support.moduleOf(line, tenantId);
			boolean isFab = module.fabrication();
			String qty = isFab ? "marked_qty" : "mark_qty";
			String weight = isFab ? "total_marked_wgt" : "total_mark_weight";
			String table = module.productionTable();
			if (!support.usable(table, "drawing_no", "mark_no", "ra_no", qty, weight, "line_id", "tenant_id")) {
				continue;
			}
			String qtyAgg = isFab ? "MAX" : "SUM";
			String weightAgg = isFab && markTotals ? "MAX" : "SUM";
			for (Map<String, Object> row : support.jdbc().queryForList(
					"SELECT drawing_no, mark_no, TRIM(ra_no) AS ra_no, " + qtyAgg + "(" + qty + ") AS q, " + weightAgg + "("
							+ weight + ") AS w FROM " + TableSchemaService.quote(table)
							+ " WHERE tenant_id = ? AND line_id = ? AND COALESCE(TRIM(ra_no), '') <> ''"
							+ " GROUP BY drawing_no, mark_no, TRIM(ra_no)",
					tenantId, line.lineId())) {
				String rowRa = text(row.get("ra_no"));
				Long number = ReportSupport.raNumber(rowRa);
				boolean present = rowRa.equalsIgnoreCase(ra);
				boolean previous = !present && current != null && number != null && number < current;
				if (!present && !previous) {
					continue;
				}
				String drawing = text(row.get("drawing_no"));
				String markNo = text(row.get("mark_no"));
				Mark mark = marks.computeIfAbsent(key(drawing, markNo), k -> {
					Mark m = new Mark();
					m.drawing = drawing;
					m.mark = markNo;
					return m;
				});
				Cell cell = mark.cells.computeIfAbsent(line.lineId(), k -> new Cell());
				BigDecimal q = num(row.get("q"));
				BigDecimal w = num(row.get("w"));
				if (present) {
					cell.presentQty = cell.presentQty.add(q);
					cell.presentWeight = cell.presentWeight.add(w);
				} else {
					cell.previousQty = cell.previousQty.add(q);
					cell.previousWeight = cell.previousWeight.add(w);
				}
				if (q.signum() > 0 || w.signum() > 0) {
					cell.ras.add(rowRa);
				}
			}
		}
		Map<String, BigDecimal> itemWeights = itemWeights(tenantId, ids);
		List<Mark> ordered = new ArrayList<>(marks.values());
		ordered.removeIf(mark -> mark.drawing.isEmpty() && mark.mark.isEmpty());
		ordered.sort(Comparator.<Mark, String>comparing(m -> m.drawing, ReportSupport::compareNatural)
				.thenComparing(m -> m.mark, ReportSupport::compareNatural));
		String[] fields = { "uptoPreviousQty", "uptoPreviousWgt", "presentQty", "presentWgt", "cumulativeQty", "cumulativeWgt" };
		Map<Long, Map<String, BigDecimal>> totals = new LinkedHashMap<>();
		for (Line line : lines) {
			Map<String, BigDecimal> sum = new LinkedHashMap<>();
			for (String field : fields) {
				sum.put(field, BigDecimal.ZERO);
			}
			totals.put(line.lineId(), sum);
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		int index = 1;
		for (Mark mark : ordered) {
			Map<String, Object> services = new LinkedHashMap<>();
			for (Line line : lines) {
				Cell cell = mark.cells.get(line.lineId());
				if (cell == null) {
					continue;
				}
				Map<String, Object> out = new LinkedHashMap<>();
				out.put("uptoPreviousQty", cell.previousQty);
				out.put("uptoPreviousWgt", r3(tonnes(cell.previousWeight)));
				out.put("presentQty", cell.presentQty);
				out.put("presentWgt", r3(tonnes(cell.presentWeight)));
				out.put("cumulativeQty", cell.previousQty.add(cell.presentQty));
				out.put("cumulativeWgt", r3(tonnes(cell.previousWeight.add(cell.presentWeight))));
				out.put("raNos", cell.ras.isEmpty() ? "-" : ReportSupport.raList(cell.ras));
				services.put(String.valueOf(line.lineId()), out);
				Map<String, BigDecimal> sum = totals.get(line.lineId());
				for (String field : fields) {
					sum.merge(field, num(out.get(field)), BigDecimal::add);
				}
			}
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("sNo", index++);
			row.put("drawingNo", mark.drawing);
			row.put("markNo", mark.mark);
			row.put("itemWeight", r3(itemWeights.getOrDefault(key(mark.drawing, mark.mark), BigDecimal.ZERO)));
			row.put("services", services);
			rows.add(row);
		}
		Map<String, Object> serviceTotals = new LinkedHashMap<>();
		totals.forEach((lineId, sum) -> {
			Map<String, Object> out = new LinkedHashMap<>();
			sum.forEach((field, value) -> out.put(field, field.endsWith("Wgt") ? r3(value) : value));
			serviceTotals.put(String.valueOf(lineId), out);
		});
		Map<String, Object> totalRow = new LinkedHashMap<>();
		totalRow.put("services", serviceTotals);
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("services", DrawingReports.groups(lines));
		result.put("rows", rows);
		result.put("totals", totalRow);
		return result;
	}

	private Map<String, BigDecimal> itemWeights(Long tenantId, List<Long> ids) {
		Map<String, BigDecimal> weights = new LinkedHashMap<>();
		List<Object> args = new ArrayList<>(List.of(tenantId));
		args.addAll(ids);
		ModuleSetup fab = support.fabricationModule(tenantId);
		if (fab != null && support.usable(fab.sourceTable(), "drawing_no", "mark_no", "total_item_weight", "order_id", "tenant_id")) {
			for (Map<String, Object> row : support.jdbc().queryForList(
					"SELECT drawing_no, mark_no, SUM(total_item_weight) AS w FROM " + TableSchemaService.quote(fab.sourceTable())
							+ " WHERE tenant_id = ? AND order_id IN (" + placeholders(ids.size()) + ") GROUP BY drawing_no, mark_no",
					args.toArray())) {
				weights.put(key(row.get("drawing_no"), row.get("mark_no")), tonnes(num(row.get("w"))));
			}
		}
		for (ModuleSetup stage : support.stageModules(tenantId)) {
			if (!support.usable(stage.sourceTable(), "drawing_no", "mark_no", "mark_weight", "order_id", "tenant_id")) {
				continue;
			}
			for (Map<String, Object> row : support.jdbc().queryForList(
					"SELECT drawing_no, mark_no, SUM(mark_weight) AS w FROM " + TableSchemaService.quote(stage.sourceTable())
							+ " WHERE tenant_id = ? AND order_id IN (" + placeholders(ids.size()) + ") GROUP BY drawing_no, mark_no",
					args.toArray())) {
				weights.putIfAbsent(key(row.get("drawing_no"), row.get("mark_no")), tonnes(num(row.get("w"))));
			}
		}
		return weights;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> measurement(Long orderId, Long lineId, List<String> raNos) {
		Long tenantId = support.tenant();
		if (orderId == null) {
			throw new InvalidRequestException("Select a work order.");
		}
		Header header = support.requireHeaders(tenantId, List.of(orderId)).values().iterator().next();
		if (lineId == null) {
			throw new InvalidRequestException("Choose a service description.");
		}
		Line line = support.lines(tenantId, List.of(header.orderId())).stream()
				.filter(candidate -> lineId.equals(candidate.lineId()))
				.findFirst()
				.orElseThrow(() -> new InvalidRequestException("The service description is not part of this work order."));
		ModuleSetup module = support.moduleOf(line, tenantId);
		if (module == null) {
			throw new InvalidRequestException("This service description has no production set up.");
		}
		List<String> ras = new ArrayList<>(new LinkedHashSet<>(raNos == null ? List.<String>of() : raNos));
		ras.removeIf(ra -> !StringUtils.hasText(ra));
		ras.replaceAll(String::trim);
		if (ras.isEmpty()) {
			throw new InvalidRequestException("Choose at least one RA No.");
		}
		ras.sort(ReportSupport::compareRa);
		String request = orderId + "|" + lineId + "|" + ras;
		return support.report(tenantId, "billing-measurement", request, List.of(header.orderId()),
				List.of(module.productionTable()), () -> buildMeasurement(tenantId, line, module, ras));
	}

	private Map<String, Object> buildMeasurement(Long tenantId, Line line, ModuleSetup module, List<String> ras) {
		String kind = support.setup().uomKind(line.uom(), tenantId);
		boolean isFab = module.fabrication();
		List<Map<String, Object>> bom = new ArrayList<>();
		Map<String, Object> labels = new LinkedHashMap<>();
		String remarksLabel = null;
		if (isFab) {
			for (Column column : support.setup().columns(module.code(), kind, tenantId, "ROW")) {
				if ("remarks".equals(column.field())) {
					remarksLabel = column.label();
					continue;
				}
				Map<String, Object> col = new LinkedHashMap<>();
				col.put("key", column.field());
				col.put("label", column.label());
				col.put("format", NUMBER_TYPES.contains(column.type()) ? ("int".equals(column.type()) ? "int" : "number") : "text");
				bom.add(col);
			}
			for (Column column : support.setup().columns(module.code(), kind, tenantId, "HEADER")) {
				if (HEADER_KEYS.contains(column.field()) && StringUtils.hasText(column.label())) {
					labels.put(column.field(), column.label());
				}
			}
		}
		if (StringUtils.hasText(remarksLabel)) {
			labels.put("remarks", remarksLabel);
		}
		String table = module.productionTable();
		String qty = isFab ? "marked_qty" : "mark_qty";
		String weight = "mark_weight";
		String total = isFab ? "total_marked_wgt" : "total_mark_weight";
		List<Map<String, Object>> source = List.of();
		if (support.usable(table, "drawing_no", "mark_no", "ra_no", qty, total, "line_id", "tenant_id")) {
			List<Object> args = new ArrayList<>(List.of(tenantId, line.lineId()));
			args.addAll(ras);
			source = support.jdbc().queryForList(
					"SELECT * FROM " + TableSchemaService.quote(table) + " WHERE tenant_id = ? AND line_id = ? AND TRIM(ra_no) IN ("
							+ placeholders(ras.size()) + ")",
					args.toArray());
		}
		List<Map<String, Object>> sorted = new ArrayList<>(source);
		sorted.sort(Comparator.<Map<String, Object>, String>comparing(row -> text(row.get("drawing_no")), ReportSupport::compareNatural)
				.thenComparing(row -> text(row.get("mark_no")), ReportSupport::compareNatural)
				.thenComparing(row -> text(row.get("ra_no")), ReportSupport::compareRa)
				.thenComparing(row -> ReportSupport.asLong(row.get("id")) == null ? 0L : ReportSupport.asLong(row.get("id"))));
		List<Map<String, Object>> rows = new ArrayList<>();
		BigDecimal grandTotal = BigDecimal.ZERO;
		BigDecimal qtyTotal = BigDecimal.ZERO;
		if (isFab) {
			Map<String, List<Map<String, Object>>> groups = new LinkedHashMap<>();
			for (Map<String, Object> row : sorted) {
				groups.computeIfAbsent(key(row.get("drawing_no"), row.get("mark_no")) + "\u0001" + text(row.get("ra_no")),
						k -> new ArrayList<>()).add(row);
			}
			for (List<Map<String, Object>> group : groups.values()) {
				BigDecimal markWeight = BigDecimal.ZERO;
				int item = 1;
				for (Map<String, Object> src : group) {
					Map<String, Object> out = new LinkedHashMap<>();
					out.put("drawingNo", item == 1 ? text(src.get("drawing_no")) : "");
					out.put("markNo", item == 1 ? text(src.get("mark_no")) : "");
					out.put("raNo", item == 1 ? text(src.get("ra_no")) : "");
					for (Map<String, Object> col : bom) {
						String field = String.valueOf(col.get("key"));
						Object value = src.get(ProductionFormulas.snake(field));
						if ("attribute1N".equals(field) && (value == null || String.valueOf(value).isBlank())) {
							value = item;
						}
						out.put(field, "text".equals(col.get("format")) ? text(value) : value == null ? null : r3(num(value)));
					}
					out.put("remarks", text(src.get("remarks")));
					if ("Y".equalsIgnoreCase(text(src.get("edited_flag")))) {
						out.put("_changed", true);
					}
					rows.add(out);
					markWeight = markWeight.add(ProductionFormulas.measure(src, kind));
					item++;
				}
				BigDecimal markQty = num(group.get(0).get(qty));
				BigDecimal totalWeight = r3(r3(markWeight).multiply(markQty));
				Map<String, Object> subtotal = new LinkedHashMap<>();
				subtotal.put("_type", "subtotal");
				subtotal.put("markWeight", r3(markWeight));
				subtotal.put("markedQty", markQty);
				subtotal.put("totalMarkedWgt", totalWeight);
				rows.add(subtotal);
				grandTotal = grandTotal.add(totalWeight);
				qtyTotal = qtyTotal.add(markQty);
			}
		} else {
			for (Map<String, Object> src : sorted) {
				Map<String, Object> out = new LinkedHashMap<>();
				out.put("drawingNo", text(src.get("drawing_no")));
				out.put("markNo", text(src.get("mark_no")));
				out.put("raNo", text(src.get("ra_no")));
				out.put("markWeight", r3(num(src.get(weight))));
				out.put("markedQty", num(src.get(qty)));
				out.put("totalMarkedWgt", r3(num(src.get(total))));
				out.put("remarks", text(src.get("remarks")));
				rows.add(out);
				grandTotal = grandTotal.add(r3(num(src.get(total))));
				qtyTotal = qtyTotal.add(num(src.get(qty)));
			}
		}
		Map<String, Object> totals = new LinkedHashMap<>();
		totals.put("markedQty", qtyTotal);
		totals.put("totalMarkedWgt", r3(grandTotal));
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("dataModule", module.code());
		result.put("uom", line.uom());
		result.put("uomKind", kind);
		result.put("serviceDesc", line.serviceDesc());
		result.put("bomColumns", bom);
		result.put("labels", labels);
		result.put("raNumbers", ras);
		result.put("rows", rows);
		result.put("totals", totals);
		return result;
	}
}
