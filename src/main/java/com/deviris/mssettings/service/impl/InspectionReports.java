package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.CurrentUserService;
import com.deviris.mssettings.service.impl.BillingInvoices.Document;
import com.deviris.mssettings.service.impl.ConfigModule.Field;
import com.deviris.mssettings.service.impl.ConfigModule.Module;
import com.deviris.mssettings.service.impl.ConfigModule.Tab;
import com.deviris.mssettings.service.impl.ProductionSetup.ModuleSetup;
import com.deviris.mssettings.service.impl.ReportSupport.Header;
import com.deviris.mssettings.service.impl.RtfDocument.Cell;
import com.deviris.mssettings.service.impl.TableSchemaService.TableSchema;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.deviris.mssettings.service.impl.BillingInvoices.display;
import static com.deviris.mssettings.service.impl.BillingInvoices.num;
import static com.deviris.mssettings.service.impl.ConfigModule.decimal;
import static com.deviris.mssettings.service.impl.ConfigModule.map;
import static com.deviris.mssettings.service.impl.ConfigModule.maps;
import static com.deviris.mssettings.service.impl.ConfigModule.strings;
import static com.deviris.mssettings.service.impl.ReportSupport.asLong;
import static com.deviris.mssettings.service.impl.ReportSupport.compareNatural;
import static com.deviris.mssettings.service.impl.ReportSupport.option;
import static com.deviris.mssettings.service.impl.ReportSupport.page;
import static com.deviris.mssettings.service.impl.ReportSupport.placeholders;
import static com.deviris.mssettings.service.impl.ReportSupport.text;

@Service
public class InspectionReports {

	static final String ENTITY = "INSPECTION_REPORT";
	private static final String VIEW = "report";

	private final ConfigModule config;
	private final ReportSupport support;
	private final ProductionStore store;
	private final CurrentUserService currentUser;

	public InspectionReports(ConfigModule config, ReportSupport support, ProductionStore store, CurrentUserService currentUser) {
		this.config = config;
		this.support = support;
		this.store = store;
		this.currentUser = currentUser;
	}

	private record Source(String table, String building, String drawing, String mark, String markedQty, String markWeight,
			String sectionCode, String sectionName, String production, String productionBuilding, String asMade,
			String asMadeAggregate, String sourceLink) {
	}

	@Transactional(readOnly = true)
	public Map<String, Object> drawings(List<Long> orderIds, List<String> buildings, String search) {
		Module module = config.load(ENTITY);
		Source source = source(module);
		List<Long> ids = support.ids(orderIds);
		if (ids.isEmpty()) {
			return page(List.of(), 1, null);
		}
		List<Object> args = new ArrayList<>(List.of(support.tenant()));
		args.addAll(ids);
		StringBuilder sql = new StringBuilder("SELECT DISTINCT TRIM(").append(source.drawing()).append(") AS v FROM ")
				.append(TableSchemaService.quote(source.table())).append(" WHERE tenant_id = ? AND order_id IN (")
				.append(placeholders(ids.size())).append(") AND COALESCE(TRIM(").append(source.drawing()).append("), '') <> ''");
		List<String> wanted = clean(buildings);
		if (!wanted.isEmpty()) {
			sql.append(" AND TRIM(").append(source.building()).append(") IN (").append(placeholders(wanted.size())).append(")");
			args.addAll(wanted);
		}
		if (StringUtils.hasText(search)) {
			sql.append(" AND ").append(source.drawing()).append(" ILIKE ?");
			args.add("%" + search.trim() + "%");
		}
		return options(support.jdbc().queryForList(sql.toString(), String.class, args.toArray()));
	}

	@Transactional(readOnly = true)
	public Map<String, Object> marks(List<Long> orderIds, List<String> drawingNos, String search) {
		Module module = config.load(ENTITY);
		Source source = source(module);
		List<Long> ids = support.ids(orderIds);
		List<String> drawings = clean(drawingNos);
		if (ids.isEmpty() || drawings.isEmpty()) {
			return page(List.of(), 1, null);
		}
		List<Object> args = new ArrayList<>(List.of(support.tenant()));
		args.addAll(ids);
		args.addAll(drawings);
		String sql = "SELECT DISTINCT TRIM(" + source.mark() + ") AS v FROM " + TableSchemaService.quote(source.table())
				+ " WHERE tenant_id = ? AND order_id IN (" + placeholders(ids.size()) + ") AND TRIM(" + source.drawing()
				+ ") IN (" + placeholders(drawings.size()) + ") AND COALESCE(TRIM(" + source.mark() + "), '') <> ''";
		if (StringUtils.hasText(search)) {
			sql += " AND " + source.mark() + " ILIKE ?";
			args.add("%" + search.trim() + "%");
		}
		return options(support.jdbc().queryForList(sql, String.class, args.toArray()));
	}

	@Transactional(readOnly = true)
	public Map<String, Object> details(Long orderId, String drawingNo, String markNo) {
		Module module = config.load(ENTITY);
		Source source = source(module);
		Long tenantId = support.tenant();
		if (orderId == null || !StringUtils.hasText(drawingNo) || !StringUtils.hasText(markNo)) {
			throw new InvalidRequestException(module.message("selectMark", "Please select Work Order, Drawing No and Mark No."));
		}
		Header header = support.headers(tenantId, List.of(orderId)).get(orderId);
		if (header == null) {
			throw new InvalidRequestException(module.message("orderNotFound", "The selected work order was not found."));
		}
		String sourceId = support.schema(source.table()).idColumn();
		List<Map<String, Object>> drawingRows = support.jdbc().queryForList(
				"SELECT " + TableSchemaService.quote(sourceId) + " AS id, line_id, TRIM(" + source.building() + ") AS building, "
						+ source.markedQty() + " AS qty, " + source.markWeight() + " AS wgt, " + source.sectionCode() + " AS code, "
						+ source.sectionName() + " AS name FROM " + TableSchemaService.quote(source.table())
						+ " WHERE tenant_id = ? AND order_id = ? AND TRIM(" + source.drawing() + ") = TRIM(?) AND TRIM("
						+ source.mark() + ") = TRIM(?) ORDER BY " + TableSchemaService.quote(sourceId),
				tenantId, orderId, drawingNo, markNo);
		if (drawingRows.isEmpty()) {
			throw new InvalidRequestException(module.message("markNotFound", "No drawing entry found for this Mark No."));
		}
		Map<String, Object> firstRow = drawingRows.get(0);
		BigDecimal drawingWeight = num(firstRow.get("wgt"));
		BigDecimal asMade = BigDecimal.ZERO;
		List<Map<String, Object>> pairs = new ArrayList<>();
		if (support.usable(source.production(), "order_id", "tenant_id", source.drawing(), source.mark(), source.asMade())) {
			String agg = "MAX".equalsIgnoreCase(source.asMadeAggregate()) ? "MAX" : "SUM";
			asMade = num(support.jdbc().queryForObject("SELECT COALESCE(" + agg + "(" + source.asMade() + "), 0) FROM "
					+ TableSchemaService.quote(source.production()) + " WHERE tenant_id = ? AND order_id = ? AND TRIM("
					+ source.drawing() + ") = TRIM(?) AND TRIM(" + source.mark() + ") = TRIM(?)",
					BigDecimal.class, tenantId, orderId, drawingNo, markNo));
			if (support.usable(source.production(), source.sourceLink(), source.sectionCode(), source.sectionName())) {
				Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
				drawingRows.forEach(row -> byId.put(text(row.get("id")), row));
				Set<String> seen = new LinkedHashSet<>();
				for (Map<String, Object> made : support.jdbc().queryForList("SELECT " + source.sourceLink() + " AS src, "
						+ source.sectionCode() + " AS code, " + source.sectionName() + " AS name FROM "
						+ TableSchemaService.quote(source.production()) + " WHERE tenant_id = ? AND order_id = ? AND TRIM("
						+ source.drawing() + ") = TRIM(?) AND TRIM(" + source.mark() + ") = TRIM(?) ORDER BY "
						+ TableSchemaService.quote(support.schema(source.production()).idColumn()),
						tenantId, orderId, drawingNo, markNo)) {
					Map<String, Object> drawn = byId.get(text(made.get("src")));
					if (drawn == null) {
						continue;
					}
					String planned = section(drawn);
					String used = section(made);
					if (!planned.equalsIgnoreCase(used) && seen.add(planned + "|" + used)) {
						Map<String, Object> pair = new LinkedHashMap<>();
						pair.put("asPerDrg", planned);
						pair.put("sectionUsed", used);
						pairs.add(pair);
					}
				}
			}
		}
		drawingWeight = drawingWeight.setScale(2, RoundingMode.HALF_UP);
		asMade = asMade.setScale(2, RoundingMode.HALF_UP);
		BigDecimal previous = previousCleared(module, tenantId, orderId, drawingNo, markNo, null);
		Set<String> buildings = new LinkedHashSet<>();
		drawingRows.forEach(row -> {
			if (StringUtils.hasText(text(row.get("building")))) {
				buildings.add(text(row.get("building")));
			}
		});
		Map<String, Object> auto = new LinkedHashMap<>();
		auto.put("clientName", header.client());
		auto.put("workOrder", header.orderNumber());
		auto.put("projectName", header.department());
		auto.put("buildingName", String.join(", ", buildings));
		auto.put("location", String.join(", ", buildings) + (StringUtils.hasText(header.department()) ? " - " + header.department() : ""));
		auto.put("drawingNo", drawingNo);
		auto.put("markNo", markNo);
		auto.put("drawingEntryId", firstRow.get("id"));
		auto.put("sheet", sheet(module, drawingNo));
		auto.put("markedQty", plain(firstRow.get("qty")));
		auto.put("previousCleared", plain(previous));
		auto.put("drawingWeight", drawingWeight.toPlainString());
		auto.put("asMadeWeight", asMade.toPlainString());
		auto.put("weightDifference", drawingWeight.subtract(asMade).setScale(2, RoundingMode.HALF_UP).toPlainString());
		Set<String> planned = new LinkedHashSet<>();
		Set<String> used = new LinkedHashSet<>();
		pairs.forEach(pair -> {
			planned.add(text(pair.get("asPerDrg")));
			used.add(text(pair.get("sectionUsed")));
		});
		auto.put("sectionsAsPerDrg", String.join(", ", planned));
		auto.put("sectionsUsed", String.join(", ", used));
		auto.put("today", LocalDate.now().toString());
		Tab tab = module.tab(VIEW);
		Map<String, Object> defaults = new LinkedHashMap<>();
		for (Field field : tab.fields()) {
			String key = field.attr("auto");
			if (StringUtils.hasText(key) && auto.containsKey(key)) {
				defaults.put(field.javaName(), auto.get(key));
			} else if (StringUtils.hasText(field.attr("defaultValue"))) {
				defaults.put(field.javaName(), field.attr("defaultValue"));
			}
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("auto", auto);
		result.put("defaults", defaults);
		result.put("sectionPairs", pairs);
		return result;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> nextNumber(String prefix) {
		Module module = config.load(ENTITY);
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("reportNo", next(module, schema(module), prefix));
		return result;
	}

	@Transactional
	public Map<String, Object> save(Map<String, Object> body) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(VIEW);
		TableSchema schema = schema(module);
		Long tenantId = support.tenant();
		Map<String, Object> request = body == null ? Map.of() : body;
		Map<String, Object> filters = map(request.get("filters"));
		Map<String, Object> raw = map(request.get("values"));
		Long orderId = asLong(filters.get("orderId"));
		String drawingNo = text(filters.get("drawingNo"));
		String markNo = text(filters.get("markNo"));
		Map<String, Object> details = details(orderId, drawingNo, markNo);
		Map<String, Object> auto = map(details.get("auto"));
		Map<String, Object> values = new LinkedHashMap<>();
		for (Field field : tab.fields()) {
			if ("FILTER".equalsIgnoreCase(field.position()) || "COLUMN".equalsIgnoreCase(field.position())) {
				continue;
			}
			String computed = field.attr("compute");
			if (StringUtils.hasText(computed)) {
				continue;
			}
			Object value = raw.get(field.javaName());
			if (isLocked(field) && StringUtils.hasText(field.attr("auto"))) {
				value = auto.get(field.attr("auto"));
			}
			Object checked = config.check(field, value, "");
			values.put(field.javaName(), checked instanceof LocalDate date ? date.toString() : checked);
		}
		BigDecimal previous = num(valueByRole(tab, values, "previousCleared"));
		BigDecimal offered = num(valueByRole(tab, values, "offered"));
		BigDecimal markedQty = num(auto.get("markedQty"));
		for (Field field : tab.fields()) {
			String computed = field.attr("compute");
			if ("cumulative".equalsIgnoreCase(computed)) {
				values.put(field.javaName(), plain(previous.add(offered)));
			} else if ("weightDifference".equalsIgnoreCase(computed)) {
				values.put(field.javaName(), auto.get("weightDifference"));
			} else if ("reportNo".equalsIgnoreCase(computed)) {
				values.put(field.javaName(), null);
			}
		}
		if (markedQty.signum() > 0 && previous.add(offered).compareTo(markedQty) > 0
				&& !"N".equalsIgnoreCase(module.attr("limitToMarkedQty"))) {
			throw new InvalidRequestException(module.message("overQty",
					"Cumulative qty cleared cannot be more than the drawing qty (" + plain(markedQty) + ")."));
		}
		String prefix = text(valueByRole(tab, values, "prefix"));
		String reportNo = next(module, schema, prefix);
		for (Field field : tab.fields()) {
			if ("reportNo".equalsIgnoreCase(field.attr("compute"))) {
				values.put(field.javaName(), reportNo);
			}
		}
		Integer exists = support.jdbc().queryForObject("SELECT COUNT(*) FROM " + TableSchemaService.quote(schema.tableName())
				+ " WHERE tenant_id = ? AND LOWER(TRIM(inspection_report_no)) = LOWER(TRIM(?))", Integer.class, tenantId, reportNo);
		if (exists != null && exists > 0) {
			throw new InvalidRequestException(module.message("duplicate", "Inspection Report No already exists: " + reportNo));
		}
		List<Map<String, Object>> dimensions = new ArrayList<>();
		for (Map<String, Object> row : maps(request.get("dimensions"))) {
			Map<String, Object> clean = new LinkedHashMap<>();
			boolean any = false;
			for (Field field : tab.at("COLUMN")) {
				String value = text(row.get(field.javaName()));
				clean.put(field.javaName(), value);
				any = any || StringUtils.hasText(value);
			}
			if (any) {
				dimensions.add(clean);
			}
		}
		Map<String, Object> row = new LinkedHashMap<>();
		for (Field field : tab.fields()) {
			if (field.column() != null && values.containsKey(field.javaName())) {
				row.put(field.column(), values.get(field.javaName()));
			}
		}
		row.put("inspection_report_no", reportNo);
		row.put("order_id", orderId);
		row.put("drawing_entry_id", auto.get("drawingEntryId"));
		row.put("client_name", auto.get("clientName"));
		row.put("work_order", auto.get("workOrder"));
		row.put("project_name", auto.get("projectName"));
		row.put("building_name", auto.get("buildingName"));
		row.put("drawing_no", drawingNo);
		row.put("mark_no", markNo);
		row.put("drawing_marked_weight", auto.get("drawingWeight"));
		row.put("total_fabrication_marked_weight", auto.get("asMadeWeight"));
		row.put("inspection_report_file_name", ("Inspection_Report_" + reportNo).replaceAll("[^A-Za-z0-9._-]+", "_") + ".rtf");
		row.put("inspection_report_type", "application/rtf");
		Map<String, Object> document = new LinkedHashMap<>();
		document.put("filters", filters);
		document.put("auto", auto);
		document.put("values", values);
		document.put("dimensions", dimensions);
		document.put("sectionPairs", details.get("sectionPairs"));
		row.put("details_json", config.write(document));
		row.replaceAll((key, value) -> value instanceof String text && text.isBlank() ? null : value);
		Object id = store.insert(schema, row, tenantId, currentUser.requireCurrentUserId());
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("id", id);
		result.put("reportNo", reportNo);
		result.put("message", module.message("saved", "Inspection report saved successfully!"));
		return result;
	}

	@Transactional(readOnly = true)
	public List<Map<String, Object>> list(String search) {
		Module module = config.load(ENTITY);
		TableSchema schema = schema(module);
		List<Object> args = new ArrayList<>(List.of(support.tenant()));
		String sql = "SELECT * FROM " + TableSchemaService.quote(schema.tableName()) + " WHERE tenant_id = ?";
		if (StringUtils.hasText(search)) {
			sql += " AND (inspection_report_no ILIKE ? OR work_order ILIKE ? OR mark_no ILIKE ?)";
			String like = "%" + search.trim() + "%";
			args.add(like);
			args.add(like);
			args.add(like);
		}
		sql += " ORDER BY " + TableSchemaService.quote(schema.idColumn()) + " DESC";
		List<Map<String, Object>> out = new ArrayList<>();
		for (Map<String, Object> row : support.jdbc().queryForList(sql, args.toArray())) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("id", row.get(schema.idColumn()));
			item.put("reportNo", row.get("inspection_report_no"));
			item.put("clientName", row.get("client_name"));
			item.put("workOrder", row.get("work_order"));
			item.put("drawingNo", row.get("drawing_no"));
			item.put("markNo", row.get("mark_no"));
			item.put("reportDate", text(row.get("report_date")));
			item.put("offeredQty", plain(row.get("present_inspection_qty")));
			item.put("cumulativeQty", plain(row.get("cumulative_inspection_qty")));
			item.put("fileName", row.get("inspection_report_file_name"));
			out.add(item);
		}
		return out;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> get(String reportNo) {
		Module module = config.load(ENTITY);
		TableSchema schema = schema(module);
		Map<String, Object> row = byNumber(module, schema, reportNo);
		Map<String, Object> result = new LinkedHashMap<>(config.json(row.get("details_json")));
		result.put("id", row.get(schema.idColumn()));
		result.put("reportNo", row.get("inspection_report_no"));
		result.put("fileName", row.get("inspection_report_file_name"));
		return result;
	}

	@Transactional(readOnly = true)
	public Document rtf(String reportNo) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(VIEW);
		TableSchema schema = schema(module);
		Map<String, Object> row = byNumber(module, schema, reportNo);
		Map<String, Object> document = config.json(row.get("details_json"));
		Map<String, Object> values = map(document.get("values"));
		Map<String, Object> auto = map(document.get("auto"));
		RtfDocument doc = new RtfDocument();
		int w = doc.width();
		doc.coloredHeading(tab.label("title", "INSPECTION REPORT"), 30, 'c');
		doc.paragraph(tab.label("reportNo", "Report No") + ": " + text(row.get("inspection_report_no")), 'c', true, 20);
		doc.space();
		int[] pair = RtfDocument.split(w, 2, 3, 2, 3);
		List<String[]> info = new ArrayList<>();
		info.add(new String[] { tab.label("client", "Client"), text(auto.get("clientName")) });
		info.add(new String[] { tab.label("project", "Project"), text(auto.get("projectName")) });
		info.add(new String[] { tab.label("workOrder", "Work Order"), text(auto.get("workOrder")) });
		info.add(new String[] { tab.label("location", "Location"), text(auto.get("location")) });
		info.add(new String[] { tab.label("drawingNo", "Drawing No"), text(auto.get("drawingNo")) });
		info.add(new String[] { tab.label("markNo", "Mark No"), text(auto.get("markNo")) });
		for (Field field : tab.at("HEADER")) {
			if ("reportNo".equalsIgnoreCase(field.attr("compute")) || "N".equalsIgnoreCase(field.attr("print"))) {
				continue;
			}
			Object value = values.get(field.javaName());
			info.add(new String[] { field.prompt(), field.isDate() ? display(value) : text(value) });
		}
		for (int i = 0; i < info.size(); i += 2) {
			String[] left = info.get(i);
			String[] right = i + 1 < info.size() ? info.get(i + 1) : new String[] { "", "" };
			doc.row(List.of(Cell.of(left[0], pair[0]).bold().shade(RtfDocument.SHADE_LIGHT), Cell.of(left[1], pair[1]),
					Cell.of(right[0], pair[2]).bold().shade(RtfDocument.SHADE_LIGHT), Cell.of(right[1], pair[3])));
		}
		List<Field> columns = tab.at("COLUMN");
		List<Map<String, Object>> dimensions = maps(document.get("dimensions"));
		if (!columns.isEmpty() && !dimensions.isEmpty()) {
			doc.space();
			doc.paragraph(tab.label("dimensions", "STAGE 1 - DIMENSIONAL CHECK"), 'l', true, 22);
			int[] parts = new int[columns.size() + 1];
			parts[0] = 1;
			List<String> head = new ArrayList<>(List.of(tab.label("sNo", "S.No")));
			for (int i = 0; i < columns.size(); i++) {
				parts[i + 1] = 3;
				head.add(columns.get(i).prompt());
			}
			List<List<String>> body = new ArrayList<>();
			int n = 1;
			for (Map<String, Object> dim : dimensions) {
				List<String> cells = new ArrayList<>(List.of(String.valueOf(n++)));
				columns.forEach(c -> cells.add(text(dim.get(c.javaName()))));
				body.add(cells);
			}
			doc.table(RtfDocument.split(w, parts), head, body, null);
		}
		List<Map<String, Object>> pairs = maps(document.get("sectionPairs"));
		if (!pairs.isEmpty()) {
			doc.space();
			doc.paragraph(tab.label("sectionChanges", "SECTION CHANGES"), 'l', true, 22);
			List<List<String>> body = new ArrayList<>();
			int n = 1;
			for (Map<String, Object> p : pairs) {
				body.add(List.of(String.valueOf(n++), text(p.get("asPerDrg")), text(p.get("sectionUsed"))));
			}
			doc.table(RtfDocument.split(w, 1, 4, 4),
					List.of(tab.label("sNo", "S.No"), tab.label("asPerDrg", "As per Drawing"), tab.label("sectionUsed", "Section Used")),
					body, null);
		}
		Map<String, List<Field>> groups = new LinkedHashMap<>();
		for (Field field : tab.at("SECTION")) {
			groups.computeIfAbsent(field.attr("group"), k -> new ArrayList<>()).add(field);
		}
		Map<String, Object> groupLabels = map(tab.attrs().get("groups"));
		int[] two = RtfDocument.split(w, 4, 6);
		for (Map.Entry<String, List<Field>> group : groups.entrySet()) {
			doc.space();
			String title = text(groupLabels.get(group.getKey()));
			doc.paragraph(StringUtils.hasText(title) ? title : group.getKey(), 'l', true, 22);
			for (Field field : group.getValue()) {
				Object value = values.get(field.javaName());
				doc.row(List.of(Cell.of(field.prompt(), two[0]).bold().shade(RtfDocument.SHADE_LIGHT),
						Cell.of(field.isDate() ? display(value) : text(value), two[1])));
			}
		}
		List<String> signatures = strings(tab.attrs().get("signatures"));
		if (!signatures.isEmpty()) {
			doc.space();
			doc.space();
			int[] parts = new int[signatures.size()];
			java.util.Arrays.fill(parts, 1);
			int[] widths = RtfDocument.split(w, parts);
			List<Cell> cells = new ArrayList<>();
			for (int i = 0; i < signatures.size(); i++) {
				cells.add(Cell.of("\n\n\n" + signatures.get(i), widths[i]).center().bold());
			}
			doc.row(cells, false);
		}
		return new Document(text(row.get("inspection_report_file_name")), doc.bytes());
	}

	private String next(Module module, TableSchema schema, String prefix) {
		String clean = text(prefix);
		if (!StringUtils.hasText(clean)) {
			throw new InvalidRequestException(module.message("prefixRequired", "Please enter the report prefix."));
		}
		String separator = StringUtils.hasText(module.attr("numberSeparator")) ? module.attr("numberSeparator") : "/";
		BigDecimal digits = decimal(module.attr("numberDigits"));
		int width = digits == null ? 3 : digits.intValue();
		String start = clean + separator;
		int max = 0;
		for (String existing : support.jdbc().queryForList("SELECT inspection_report_no FROM "
				+ TableSchemaService.quote(schema.tableName()) + " WHERE tenant_id = ? AND inspection_report_no LIKE ?",
				String.class, support.tenant(), start.replace("%", "\\%").replace("_", "\\_") + "%")) {
			String tail = text(existing).substring(start.length());
			if (tail.matches("\\d+")) {
				max = Math.max(max, Integer.parseInt(tail));
			}
		}
		return start + String.format("%0" + width + "d", max + 1);
	}

	private BigDecimal previousCleared(Module module, Long tenantId, Long orderId, String drawingNo, String markNo, Object excludeId) {
		TableSchema schema = schema(module);
		if (!schema.hasColumn("present_inspection_qty") || !schema.hasColumn("order_id")) {
			return BigDecimal.ZERO;
		}
		return num(support.jdbc().queryForObject("SELECT COALESCE(SUM(present_inspection_qty), 0) FROM "
				+ TableSchemaService.quote(schema.tableName()) + " WHERE tenant_id = ? AND order_id = ? AND TRIM(drawing_no) = TRIM(?)"
				+ " AND TRIM(mark_no) = TRIM(?)", BigDecimal.class, tenantId, orderId, drawingNo, markNo));
	}

	private String sheet(Module module, String drawingNo) {
		String pattern = StringUtils.hasText(module.attr("sheetPattern")) ? module.attr("sheetPattern")
				: "(?i)(?:SHEET\\s*)?\\(?\\s*(\\d+\\s+OF\\s+\\d+)\\s*\\)?";
		Matcher matcher = Pattern.compile(pattern).matcher(drawingNo);
		return matcher.find() ? matcher.group(1).toUpperCase(Locale.ROOT) : "";
	}

	private static Object valueByRole(Tab tab, Map<String, Object> values, String role) {
		for (Field field : tab.fields()) {
			if (role.equalsIgnoreCase(field.attr("role"))) {
				return values.get(field.javaName());
			}
		}
		return null;
	}

	private static boolean isLocked(Field field) {
		Object disabled = field.attrs().get("disabled");
		return disabled != null && ("Y".equalsIgnoreCase(String.valueOf(disabled)) || Boolean.TRUE.equals(disabled));
	}

	private static String section(Map<String, Object> row) {
		String code = text(row.get("code"));
		String name = text(row.get("name"));
		if (StringUtils.hasText(code) && StringUtils.hasText(name)) {
			return code + " - " + name;
		}
		return StringUtils.hasText(name) ? name : code;
	}

	private static String plain(Object raw) {
		if (raw == null || text(raw).isEmpty()) {
			return "";
		}
		return num(raw).stripTrailingZeros().toPlainString();
	}

	private static List<String> clean(List<String> raw) {
		Set<String> out = new LinkedHashSet<>();
		if (raw != null) {
			raw.forEach(value -> {
				if (StringUtils.hasText(value)) {
					out.add(value.trim());
				}
			});
		}
		return new ArrayList<>(out);
	}

	private static Map<String, Object> options(List<String> values) {
		List<String> sorted = new ArrayList<>(values);
		sorted.sort(ReportSupport::compareNatural);
		List<Map<String, Object>> rows = new ArrayList<>();
		sorted.forEach(value -> rows.add(option(value, value)));
		return page(rows, 1, null);
	}

	private Map<String, Object> byNumber(Module module, TableSchema schema, String reportNo) {
		if (!StringUtils.hasText(reportNo)) {
			throw new InvalidRequestException(module.message("selectReport", "Select a report number."));
		}
		List<Map<String, Object>> rows = support.jdbc().queryForList("SELECT * FROM " + TableSchemaService.quote(schema.tableName())
				+ " WHERE tenant_id = ? AND TRIM(inspection_report_no) = TRIM(?)", support.tenant(), reportNo);
		if (rows.isEmpty()) {
			throw new InvalidRequestException(module.message("notFound", "Inspection report not found."));
		}
		return rows.get(0);
	}

	private Source source(Module module) {
		ModuleSetup fab = support.fabricationModule(support.tenant());
		if (fab == null || !fab.configured()) {
			throw new InvalidRequestException(module.message("noFabrication", "The fabrication module is not set up."));
		}
		Map<String, Object> columns = map(module.attrs().get("columns"));
		Source source = new Source(fab.sourceTable(), column(columns, "building", "attribute2_v"),
				column(columns, "drawing", "drawing_no"), column(columns, "mark", "mark_no"),
				column(columns, "markedQty", "marked_qty"), column(columns, "markWeight", "total_marked_wgt"),
				column(columns, "sectionCode", "line_type"), column(columns, "sectionName", "session_name"),
				fab.productionTable(), column(columns, "productionBuilding", "building_name"),
				column(columns, "asMade", "total_item_weight"),
				StringUtils.hasText(text(columns.get("asMadeAggregate"))) ? text(columns.get("asMadeAggregate")) : "SUM",
				column(columns, "sourceLink", "source_entry_id"));
		if (!support.usable(source.table(), "order_id", "tenant_id", source.drawing(), source.mark(), source.building(),
				source.markedQty(), source.markWeight(), source.sectionCode(), source.sectionName())) {
			throw new InvalidRequestException(module.message("sourceColumns",
					"The drawing entry table " + source.table() + " is missing inspection columns."));
		}
		return source;
	}

	private static String column(Map<String, Object> columns, String key, String fallback) {
		return ConfigModule.identifier(columns.get(key), fallback);
	}

	private TableSchema schema(Module module) {
		String table = module.table("tableName", "inspection_report");
		if (!support.tableExists(table)) {
			throw new InvalidRequestException("The table " + table + " is not set up yet.");
		}
		TableSchema schema = support.schema(table);
		for (String column : List.of("tenant_id", "inspection_report_no", "details_json")) {
			if (!schema.hasColumn(column)) {
				throw new InvalidRequestException("The table " + table + " needs a " + column + " column.");
			}
		}
		return schema;
	}
}
