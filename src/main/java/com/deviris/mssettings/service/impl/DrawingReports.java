package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.impl.ProductionSetup.ModuleSetup;
import com.deviris.mssettings.service.impl.ReportSupport.Line;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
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
public class DrawingReports {

	private final ReportSupport support;

	public DrawingReports(ReportSupport support) {
		this.support = support;
	}

	private static final class Base {
		String drawing;
		String mark;
		BigDecimal qty = BigDecimal.ZERO;
		BigDecimal weight = BigDecimal.ZERO;
		BigDecimal total = BigDecimal.ZERO;
	}

	private static final class Done {
		BigDecimal qty = BigDecimal.ZERO;
		BigDecimal weight = BigDecimal.ZERO;
		Set<String> ras = new LinkedHashSet<>();
	}

	@Transactional(readOnly = true)
	public Map<String, Object> drawingStatus(List<Long> orderIds, List<String> buildings, List<Long> lineIds, boolean markTotals) {
		Long tenantId = support.tenant();
		List<Long> ids = new ArrayList<>(support.requireHeaders(tenantId, support.ids(orderIds)).keySet());
		List<Line> lines = support.moduleOrdered(support.selectedLines(tenantId, ids, lineIds), tenantId).stream()
				.filter(line -> support.moduleOf(line, tenantId) != null)
				.toList();
		String request = ids + "|" + buildings + "|" + lines.stream().map(Line::lineId).toList() + "|" + markTotals;
		return support.report(tenantId, "drawing-status", request, ids, support.productionTables(tenantId),
				() -> buildDrawingStatus(tenantId, ids, buildings, lines, markTotals));
	}

	private Map<String, Object> buildDrawingStatus(Long tenantId, List<Long> ids, List<String> buildings, List<Line> lines,
			boolean markTotals) {
		Map<String, Base> base = new LinkedHashMap<>();
		ModuleSetup fab = support.fabricationModule(tenantId);
		if (fab != null && support.usable(fab.sourceTable(), "drawing_no", "mark_no", "marked_qty", "total_item_weight",
				"total_marked_wgt", "attribute2_v", "order_id", "tenant_id")) {
			collectBase(base, "SELECT drawing_no, mark_no, MIN(marked_qty) AS q, SUM(total_item_weight) AS w,"
					+ " MIN(total_marked_wgt) AS t FROM " + TableSchemaService.quote(fab.sourceTable()), "attribute2_v", "",
					tenantId, ids, buildings);
		}
		for (ModuleSetup stage : support.stageModules(tenantId)) {
			if (!support.usable(stage.sourceTable(), "drawing_no", "mark_no", "mark_qty", "mark_weight", "total_mark_weight",
					"building_name", "prefabricated_flag", "order_id", "tenant_id")) {
				continue;
			}
			collectBase(base, "SELECT drawing_no, mark_no, MIN(mark_qty) AS q, SUM(mark_weight) AS w,"
					+ " MIN(total_mark_weight) AS t FROM " + TableSchemaService.quote(stage.sourceTable()), "building_name",
					" AND prefabricated_flag = 'Y'", tenantId, ids, buildings);
		}

		Map<Long, Map<String, Done>> done = new LinkedHashMap<>();
		for (Line line : lines) {
			ModuleSetup module = support.moduleOf(line, tenantId);
			String table = module.productionTable();
			boolean isFab = module.fabrication();
			String qty = isFab ? "marked_qty" : "mark_qty";
			String weight = isFab ? "total_marked_wgt" : "total_mark_weight";
			if (!support.usable(table, "drawing_no", "mark_no", "ra_no", qty, weight, "line_id", "tenant_id")) {
				continue;
			}
			String agg = isFab && markTotals ? "MAX" : "SUM";
			List<Map<String, Object>> rows = support.jdbc().queryForList(
					"SELECT drawing_no, mark_no, TRIM(ra_no) AS ra_no, MAX(" + qty + ") AS q, " + agg + "(" + weight + ") AS w FROM "
							+ TableSchemaService.quote(table) + " WHERE tenant_id = ? AND line_id = ?"
							+ " GROUP BY drawing_no, mark_no, TRIM(ra_no)",
					tenantId, line.lineId());
			Map<String, Done> byMark = done.computeIfAbsent(line.lineId(), k -> new LinkedHashMap<>());
			for (Map<String, Object> row : rows) {
				Done d = byMark.computeIfAbsent(key(row.get("drawing_no"), row.get("mark_no")), k -> new Done());
				d.qty = d.qty.add(num(row.get("q")));
				d.weight = d.weight.add(num(row.get("w")));
				if (StringUtils.hasText(text(row.get("ra_no")))) {
					d.ras.add(text(row.get("ra_no")));
				}
			}
		}

		List<Base> marks = new ArrayList<>(base.values());
		marks.sort(Comparator.<Base, String>comparing(b -> b.drawing, ReportSupport::compareNatural)
				.thenComparing(b -> b.mark, ReportSupport::compareNatural));
		List<Map<String, Object>> rows = new ArrayList<>();
		BigDecimal qtyTotal = BigDecimal.ZERO;
		BigDecimal weightTotal = BigDecimal.ZERO;
		BigDecimal markTotal = BigDecimal.ZERO;
		Map<Long, BigDecimal[]> serviceTotals = new LinkedHashMap<>();
		lines.forEach(line -> serviceTotals.put(line.lineId(), new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO }));
		for (Base mark : marks) {
			Map<String, Object> services = new LinkedHashMap<>();
			String markKey = key(mark.drawing, mark.mark);
			for (Line line : lines) {
				Done d = done.getOrDefault(line.lineId(), Map.of()).get(markKey);
				if (d == null) {
					continue;
				}
				BigDecimal tonnes = r3(tonnes(d.weight));
				Map<String, Object> cell = new LinkedHashMap<>();
				cell.put("qty", d.qty);
				cell.put("weight", tonnes);
				cell.put("raNos", ReportSupport.raList(d.ras));
				services.put(String.valueOf(line.lineId()), cell);
				BigDecimal[] sum = serviceTotals.get(line.lineId());
				sum[0] = sum[0].add(d.qty);
				sum[1] = sum[1].add(tonnes);
			}
			BigDecimal weight = r3(tonnes(mark.weight));
			BigDecimal total = r3(tonnes(mark.total));
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("drawingNo", mark.drawing);
			row.put("markNo", mark.mark);
			row.put("markQty", mark.qty);
			row.put("markWeight", weight);
			row.put("totalMarkWeight", total);
			row.put("services", services);
			rows.add(row);
			qtyTotal = qtyTotal.add(mark.qty);
			weightTotal = weightTotal.add(weight);
			markTotal = markTotal.add(total);
		}
		Map<String, Object> serviceTotalOut = new LinkedHashMap<>();
		serviceTotals.forEach((lineId, sum) -> {
			Map<String, Object> cell = new LinkedHashMap<>();
			cell.put("qty", sum[0]);
			cell.put("weight", r3(sum[1]));
			serviceTotalOut.put(String.valueOf(lineId), cell);
		});
		Map<String, Object> totals = new LinkedHashMap<>();
		totals.put("markQty", qtyTotal);
		totals.put("markWeight", r3(weightTotal));
		totals.put("totalMarkWeight", r3(markTotal));
		totals.put("services", serviceTotalOut);

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("services", groups(lines));
		result.put("rows", rows);
		result.put("totals", totals);
		return result;
	}

	private void collectBase(Map<String, Base> base, String select, String buildingColumn, String extra, Long tenantId,
			List<Long> ids, List<String> buildings) {
		List<Object> args = new ArrayList<>(List.of(tenantId));
		args.addAll(ids);
		StringBuilder sql = new StringBuilder(select).append(" WHERE tenant_id = ? AND order_id IN (")
				.append(placeholders(ids.size())).append(")").append(extra);
		if (!buildings.isEmpty()) {
			sql.append(" AND TRIM(").append(buildingColumn).append(") IN (").append(placeholders(buildings.size())).append(")");
			args.addAll(buildings);
		}
		sql.append(" GROUP BY drawing_no, mark_no");
		for (Map<String, Object> row : support.jdbc().queryForList(sql.toString(), args.toArray())) {
			String drawing = text(row.get("drawing_no"));
			String mark = text(row.get("mark_no"));
			if (drawing.isEmpty() && mark.isEmpty()) {
				continue;
			}
			String markKey = key(drawing, mark);
			if (base.containsKey(markKey)) {
				continue;
			}
			Base b = new Base();
			b.drawing = drawing;
			b.mark = mark;
			b.qty = num(row.get("q"));
			b.weight = num(row.get("w"));
			b.total = num(row.get("t"));
			base.put(markKey, b);
		}
	}

	@Transactional(readOnly = true)
	public Map<String, Object> dateWise(List<Long> orderIds, String source, List<Long> lineIds, String fromDate, String toDate,
			boolean markTotals) {
		Long tenantId = support.tenant();
		List<Long> ids = new ArrayList<>(support.requireHeaders(tenantId, support.ids(orderIds)).keySet());
		String kind = ReportFilters.sourceKind(source);
		ModuleSetup module = support.setup().module(ReportFilters.sourceModule(source), tenantId);
		if (module == null || !module.configured()
				|| !(ReportFilters.DRAWING.equals(kind) || ReportFilters.PRODUCTION.equals(kind))) {
			throw new InvalidRequestException("Choose a report type.");
		}
		LocalDate from = date(fromDate, "From Date");
		LocalDate to = date(toDate, "To Date");
		if (to.isBefore(from)) {
			throw new InvalidRequestException("To Date must be on or after From Date.");
		}
		List<Long> lines = support.selectedLines(tenantId, ids, lineIds).stream()
				.filter(line -> module.code().equals(ProductionSetup.upper(line.dataModule())))
				.map(Line::lineId)
				.toList();
		boolean allLines = support.ids(lineIds).isEmpty();
		String request = ids + "|" + source + "|" + lines + "|" + from + "|" + to + "|" + markTotals + "|" + allLines;
		return support.report(tenantId, "date-wise", request, ids, support.productionTables(tenantId),
				() -> buildDateWise(tenantId, ids, kind, module, lines, allLines, from, to, markTotals));
	}

	private Map<String, Object> buildDateWise(Long tenantId, List<Long> ids, String kind, ModuleSetup module, List<Long> lines,
			boolean allLines, LocalDate from, LocalDate to, boolean markTotals) {
		boolean drawing = ReportFilters.DRAWING.equals(kind);
		String table = drawing ? module.sourceTable() : module.productionTable();
		boolean fabShape = module.fabrication();
		String qty = fabShape ? "marked_qty" : "mark_qty";
		String item = fabShape ? "total_item_weight" : "mark_weight";
		String total = fabShape ? "total_marked_wgt" : "total_mark_weight";
		List<Map<String, Object>> rows = new ArrayList<>();
		if (support.usable(table, "drawing_no", "mark_no", "ra_no", qty, item, total, "creation_date", "order_id", "tenant_id")
				&& (allLines || !lines.isEmpty())) {
			List<Object> args = new ArrayList<>(List.of(tenantId));
			args.addAll(ids);
			args.add(Date.valueOf(from));
			args.add(Date.valueOf(to.plusDays(1)));
			StringBuilder where = new StringBuilder(" WHERE tenant_id = ? AND order_id IN (").append(placeholders(ids.size()))
					.append(") AND creation_date >= ? AND creation_date < ?");
			if (!allLines && support.schema(table).hasColumn("line_id")) {
				where.append(" AND line_id IN (").append(placeholders(lines.size())).append(")");
				args.addAll(lines);
			}
			String quoted = TableSchemaService.quote(table);
			String sql;
			if (fabShape && drawing) {
				sql = "SELECT drawing_no, mark_no, DATE(creation_date) AS d, SUM(" + item + ") AS w, MAX(" + qty + ") AS q,"
						+ " MAX(" + total + ") AS t, STRING_AGG(DISTINCT NULLIF(TRIM(ra_no), ''), ', ') AS ra FROM " + quoted + where
						+ " GROUP BY drawing_no, mark_no, DATE(creation_date)";
			} else if (fabShape) {
				String agg = markTotals ? "MAX" : "SUM";
				sql = "SELECT drawing_no, mark_no, d, SUM(w) AS w, SUM(q) AS q, SUM(t) AS t,"
						+ " STRING_AGG(DISTINCT NULLIF(ra, ''), ', ') AS ra FROM (SELECT line_id, drawing_no, mark_no, TRIM(ra_no) AS ra,"
						+ " DATE(creation_date) AS d, SUM(" + item + ") AS w, MAX(" + qty + ") AS q, " + agg + "(" + total + ") AS t FROM "
						+ quoted + where + " GROUP BY line_id, drawing_no, mark_no, TRIM(ra_no), DATE(creation_date)) r"
						+ " GROUP BY line_id, drawing_no, mark_no, d";
			} else {
				sql = "SELECT drawing_no, mark_no, DATE(creation_date) AS d, " + item + " AS w, " + qty + " AS q, " + total
						+ " AS t, TRIM(ra_no) AS ra FROM " + quoted + where;
			}
			rows = support.jdbc().queryForList(sql + " ORDER BY 3, 1, 2", args.toArray());
		}
		List<Map<String, Object>> out = new ArrayList<>();
		BigDecimal weightTotal = BigDecimal.ZERO;
		BigDecimal qtyTotal = BigDecimal.ZERO;
		BigDecimal markTotal = BigDecimal.ZERO;
		int index = 1;
		for (Map<String, Object> row : rows) {
			BigDecimal weight = r3(num(row.get("w")));
			BigDecimal q = num(row.get("q"));
			BigDecimal t = r3(num(row.get("t")));
			Map<String, Object> line = new LinkedHashMap<>();
			line.put("sNo", index++);
			line.put("drawingNo", text(row.get("drawing_no")));
			line.put("markNo", text(row.get("mark_no")));
			line.put("markWeight", weight);
			line.put("markQty", q);
			line.put("totalMarkWeight", t);
			line.put("raNo", ReportSupport.raList(List.of(text(row.get("ra")).split("\\s*,\\s*"))));
			line.put("creationDate", row.get("d") == null ? "" : String.valueOf(row.get("d")));
			out.add(line);
			weightTotal = weightTotal.add(weight);
			qtyTotal = qtyTotal.add(q);
			markTotal = markTotal.add(t);
		}
		Map<String, Object> totals = new LinkedHashMap<>();
		totals.put("markWeight", r3(weightTotal));
		totals.put("markQty", qtyTotal);
		totals.put("totalMarkWeight", r3(markTotal));
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("rows", out);
		result.put("totals", totals);
		return result;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> targetDate(List<Long> orderIds, String level) {
		Long tenantId = support.tenant();
		List<Long> ids = new ArrayList<>(support.requireHeaders(tenantId, support.ids(orderIds)).keySet());
		Map<String, Object> picked = null;
		for (Map<String, Object> row : support.lookup(ReportFilters.TARGET_LEVELS, tenantId)) {
			if (ProductionSetup.upper(row.get("lookup_code")).equals(ProductionSetup.upper(level))) {
				picked = row;
			}
		}
		if (picked == null) {
			throw new InvalidRequestException("Choose a target level.");
		}
		Map<String, Object> levelRow = picked;
		ModuleSetup fab = support.fabricationModule(tenantId);
		String request = ids + "|" + levelRow + "|" + LocalDate.now();
		List<String> tables = fab == null ? List.of() : List.of(fab.sourceTable());
		return support.report(tenantId, "target-date", request, ids, tables, () -> buildTargetDate(tenantId, ids, levelRow, fab));
	}

	private Map<String, Object> buildTargetDate(Long tenantId, List<Long> ids, Map<String, Object> level, ModuleSetup fab) {
		boolean missed = "MISSED".equals(ProductionSetup.upper(level.get("attribute1")));
		long window = Math.max(0, ReportSupport.seq(level.get("attribute2")) == Integer.MAX_VALUE ? 0
				: ReportSupport.seq(level.get("attribute2")));
		String template = text(level.get("attribute4"));
		LocalDate today = support.jdbc().queryForObject("SELECT CURRENT_DATE", LocalDate.class);
		List<Map<String, Object>> rows = new ArrayList<>();
		if (fab != null && support.usable(fab.sourceTable(), "drawing_no", "mark_no", "marked_qty", "total_item_weight",
				"total_marked_wgt", "attribute2_v", "drawing_received_date", "target_date", "order_id", "tenant_id")) {
			List<Object> args = new ArrayList<>(List.of(tenantId));
			args.addAll(ids);
			rows = support.jdbc().queryForList(
					"SELECT TRIM(attribute2_v) AS building, drawing_no, mark_no, MAX(marked_qty) AS q, SUM(total_item_weight) AS w,"
							+ " MAX(total_marked_wgt) AS t, MAX(drawing_received_date) AS received, MAX(target_date) AS target FROM "
							+ TableSchemaService.quote(fab.sourceTable()) + " WHERE tenant_id = ? AND order_id IN ("
							+ placeholders(ids.size()) + ") GROUP BY order_id, TRIM(attribute2_v), drawing_no, mark_no"
							+ " HAVING MAX(target_date) IS NOT NULL",
					args.toArray());
		}
		List<Map<String, Object>> out = new ArrayList<>();
		for (Map<String, Object> row : rows) {
			LocalDate target = localDate(row.get("target"));
			if (target == null) {
				continue;
			}
			long days;
			if (missed) {
				if (!target.isBefore(today)) {
					continue;
				}
				days = ChronoUnit.DAYS.between(target, today);
			} else {
				if (target.isBefore(today) || target.isAfter(today.plusDays(window))) {
					continue;
				}
				days = ChronoUnit.DAYS.between(today, target);
			}
			Map<String, Object> line = new LinkedHashMap<>();
			line.put("buildingName", text(row.get("building")));
			line.put("drawingNo", text(row.get("drawing_no")));
			line.put("markNo", text(row.get("mark_no")));
			line.put("markQty", num(row.get("q")));
			line.put("markWeight", r3(num(row.get("w"))));
			line.put("totalMarkWeight", r3(num(row.get("t"))));
			LocalDate received = localDate(row.get("received"));
			line.put("drawingReceivedDate", received == null ? "" : received.toString());
			line.put("targetDate", target.toString());
			line.put("balanceDays", days);
			line.put("balanceStatus", StringUtils.hasText(template) ? template.replace("{days}", String.valueOf(days))
					: String.valueOf(days));
			out.add(line);
		}
		out.sort(Comparator.comparingLong(row -> (Long) row.get("balanceDays")));
		BigDecimal qty = BigDecimal.ZERO;
		BigDecimal weight = BigDecimal.ZERO;
		BigDecimal total = BigDecimal.ZERO;
		int index = 1;
		for (Map<String, Object> row : out) {
			row.put("slNo", index++);
			qty = qty.add(num(row.get("markQty")));
			weight = weight.add(num(row.get("markWeight")));
			total = total.add(num(row.get("totalMarkWeight")));
		}
		Map<String, Object> totals = new LinkedHashMap<>();
		totals.put("markQty", qty);
		totals.put("markWeight", r3(weight));
		totals.put("totalMarkWeight", r3(total));
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("today", today.toString());
		result.put("rows", out);
		result.put("totals", totals);
		return result;
	}

	static List<Map<String, Object>> groups(List<Line> lines) {
		List<Map<String, Object>> groups = new ArrayList<>();
		for (Line line : lines) {
			Map<String, Object> group = new LinkedHashMap<>();
			group.put("key", String.valueOf(line.lineId()));
			group.put("label", StringUtils.hasText(line.serviceDesc()) ? line.serviceDesc() : line.label());
			groups.add(group);
		}
		return groups;
	}

	private static LocalDate date(String raw, String label) {
		if (!StringUtils.hasText(raw)) {
			throw new InvalidRequestException("Choose the " + label + ".");
		}
		try {
			return LocalDate.parse(raw.trim().length() > 10 ? raw.trim().substring(0, 10) : raw.trim());
		} catch (DateTimeParseException ex) {
			throw new InvalidRequestException(label + " is not a valid date.");
		}
	}

	private static LocalDate localDate(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof Date sql) {
			return sql.toLocalDate();
		}
		if (value instanceof LocalDate local) {
			return local;
		}
		try {
			return LocalDate.parse(String.valueOf(value).substring(0, 10));
		} catch (RuntimeException ex) {
			return null;
		}
	}
}
