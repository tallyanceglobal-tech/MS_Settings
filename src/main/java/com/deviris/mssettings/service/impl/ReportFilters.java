package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.service.impl.ProductionSetup.ModuleSetup;
import com.deviris.mssettings.service.impl.ReportSupport.Header;
import com.deviris.mssettings.service.impl.ReportSupport.Line;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.deviris.mssettings.service.impl.ReportSupport.option;
import static com.deviris.mssettings.service.impl.ReportSupport.page;
import static com.deviris.mssettings.service.impl.ReportSupport.placeholders;
import static com.deviris.mssettings.service.impl.ReportSupport.text;

@Service
public class ReportFilters {

	static final String CATALOG = "REPORTS_ANALYTICS";
	static final String TARGET_LEVELS = "TARGET_DATE_LEVEL";
	static final String DRAWING = "DRAWING";
	static final String PRODUCTION = "PRODUCTION";

	private final ReportSupport support;

	public ReportFilters(ReportSupport support) {
		this.support = support;
	}

	@Transactional(readOnly = true)
	public List<Map<String, Object>> catalog() {
		Long tenantId = support.tenant();
		List<Map<String, Object>> out = new ArrayList<>();
		for (Map<String, Object> row : support.lookup(CATALOG, tenantId)) {
			out.add(support.catalogRow(row));
		}
		return out;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> workOrders(List<Long> clientIds, String search, Integer page, Integer size) {
		Long tenantId = support.tenant();
		List<Long> clients = support.ids(clientIds);
		List<Object> args = new ArrayList<>(List.of(tenantId));
		StringBuilder sql = new StringBuilder(
				"SELECT order_id, order_number, work_order_name, department FROM order_header_all WHERE tenant_id = ?");
		if (!clients.isEmpty()) {
			sql.append(" AND bill_to_customer_id IN (").append(placeholders(clients.size())).append(")");
			args.addAll(clients);
		}
		if (StringUtils.hasText(search)) {
			sql.append(" AND (CAST(order_number AS varchar) ILIKE ? OR work_order_name ILIKE ?)");
			String like = "%" + search.trim() + "%";
			args.add(like);
			args.add(like);
		}
		sql.append(" ORDER BY order_id DESC");
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : support.jdbc().queryForList(sql.toString(), args.toArray())) {
			String number = text(row.get("order_number"));
			String name = text(row.get("work_order_name"));
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("orderId", row.get("order_id"));
			out.put("workOrder", number);
			out.put("workOrderName", name);
			out.put("department", text(row.get("department")));
			out.put("label", StringUtils.hasText(name) ? number + " · " + name : number);
			rows.add(out);
		}
		return page(rows, page, size);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> projects(List<Long> orderIds) {
		Long tenantId = support.tenant();
		Set<String> names = new LinkedHashSet<>();
		for (Header header : support.headers(tenantId, support.ids(orderIds)).values()) {
			if (StringUtils.hasText(header.department())) {
				names.add(header.department());
			}
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		names.forEach(name -> rows.add(option(name, name)));
		return page(rows, 1, null);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> buildings(List<Long> orderIds) {
		Long tenantId = support.tenant();
		List<Long> ids = support.ids(orderIds);
		List<Map<String, Object>> rows = new ArrayList<>();
		if (ids.isEmpty()) {
			return page(rows, 1, null);
		}
		List<String> parts = new ArrayList<>();
		List<Object> args = new ArrayList<>();
		ModuleSetup fab = support.fabricationModule(tenantId);
		if (fab != null && support.usable(fab.sourceTable(), "attribute2_v", "order_id", "tenant_id")) {
			parts.add("SELECT TRIM(attribute2_v) AS b FROM " + TableSchemaService.quote(fab.sourceTable())
					+ " WHERE tenant_id = ? AND order_id IN (" + placeholders(ids.size()) + ")");
			args.add(tenantId);
			args.addAll(ids);
		}
		for (ModuleSetup stage : support.stageModules(tenantId)) {
			if (!support.usable(stage.sourceTable(), "building_name", "order_id", "tenant_id", "prefabricated_flag")) {
				continue;
			}
			parts.add("SELECT TRIM(building_name) AS b FROM " + TableSchemaService.quote(stage.sourceTable())
					+ " WHERE tenant_id = ? AND order_id IN (" + placeholders(ids.size()) + ") AND prefabricated_flag = 'Y'");
			args.add(tenantId);
			args.addAll(ids);
		}
		if (parts.isEmpty()) {
			return page(rows, 1, null);
		}
		List<String> names = support.jdbc().queryForList(
				"SELECT DISTINCT b FROM (" + String.join(" UNION ", parts) + ") u WHERE COALESCE(b, '') <> ''",
				String.class, args.toArray());
		names = new ArrayList<>(names);
		names.sort(ReportSupport::compareNatural);
		names.forEach(name -> rows.add(option(name, name)));
		return page(rows, 1, null);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> services(List<Long> orderIds, String source, List<String> modules) {
		Long tenantId = support.tenant();
		List<Long> ids = support.ids(orderIds);
		Set<String> wanted = new LinkedHashSet<>();
		if (modules != null) {
			modules.stream().filter(StringUtils::hasText).map(ProductionSetup::upper).forEach(wanted::add);
		}
		String sourceModule = sourceModule(source);
		if (sourceModule != null) {
			wanted.add(sourceModule);
		}
		Map<Long, Header> headers = support.headers(tenantId, ids);
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Line line : support.moduleOrdered(support.lines(tenantId, headers.keySet()), tenantId)) {
			ModuleSetup module = support.moduleOf(line, tenantId);
			if (module == null || (!wanted.isEmpty() && !wanted.contains(module.code()))) {
				continue;
			}
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("lineId", line.lineId());
			String label = line.label();
			if (headers.size() > 1) {
				label = label + " (" + headers.get(line.orderId()).orderNumber() + ")";
			}
			out.put("label", label);
			out.put("serviceDesc", line.serviceDesc());
			out.put("uom", line.uom());
			out.put("dataModule", module.code());
			rows.add(out);
		}
		return page(rows, 1, null);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> raNumbers(List<Long> orderIds, List<Long> lineIds, List<String> modules) {
		Long tenantId = support.tenant();
		List<Long> ids = support.ids(orderIds);
		List<Long> lines = support.ids(lineIds);
		Set<String> wanted = new LinkedHashSet<>();
		if (modules != null) {
			modules.stream().filter(StringUtils::hasText).map(ProductionSetup::upper).forEach(wanted::add);
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		if (ids.isEmpty()) {
			return page(rows, 1, null);
		}
		List<String> parts = new ArrayList<>();
		List<Object> args = new ArrayList<>();
		Set<String> tables = new LinkedHashSet<>();
		for (ModuleSetup module : support.modules(tenantId).values()) {
			if (!module.configured() || (!wanted.isEmpty() && !wanted.contains(module.code()))) {
				continue;
			}
			String table = module.productionTable();
			if (!tables.add(table) || !support.usable(table, "ra_no", "order_id", "line_id", "tenant_id")) {
				continue;
			}
			StringBuilder sql = new StringBuilder("SELECT TRIM(ra_no) AS ra FROM ").append(TableSchemaService.quote(table))
					.append(" WHERE tenant_id = ? AND order_id IN (").append(placeholders(ids.size())).append(")");
			args.add(tenantId);
			args.addAll(ids);
			if (!lines.isEmpty()) {
				sql.append(" AND line_id IN (").append(placeholders(lines.size())).append(")");
				args.addAll(lines);
			}
			parts.add(sql.toString());
		}
		if (parts.isEmpty()) {
			return page(rows, 1, null);
		}
		List<String> ras = new ArrayList<>(support.jdbc().queryForList(
				"SELECT DISTINCT ra FROM (" + String.join(" UNION ", parts) + ") u WHERE COALESCE(ra, '') <> ''",
				String.class, args.toArray()));
		ras.sort(ReportSupport::compareRa);
		ras.forEach(ra -> rows.add(option(ra, ra)));
		return page(rows, 1, null);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> dateWiseSources(String drawingSuffix) {
		Long tenantId = support.tenant();
		String suffix = StringUtils.hasText(drawingSuffix) ? drawingSuffix.trim() : "Drawing Entry";
		List<Map<String, Object>> drawing = new ArrayList<>();
		List<Map<String, Object>> production = new ArrayList<>();
		for (ModuleSetup module : support.modules(tenantId).values()) {
			if (!module.configured()) {
				continue;
			}
			String drawingLabel = module.fabrication() ? suffix : module.name() + " " + suffix;
			drawing.add(option(DRAWING + ":" + module.code(), drawingLabel));
			production.add(option(PRODUCTION + ":" + module.code(), module.name()));
		}
		List<Map<String, Object>> rows = new ArrayList<>(drawing);
		rows.addAll(production);
		return page(rows, 1, null);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> targetLevels() {
		Long tenantId = support.tenant();
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : support.lookup(TARGET_LEVELS, tenantId)) {
			rows.add(option(ProductionSetup.upper(row.get("lookup_code")), text(row.get("meaning"))));
		}
		return page(rows, 1, null);
	}

	static String sourceModule(String source) {
		if (!StringUtils.hasText(source) || !source.contains(":")) {
			return null;
		}
		return ProductionSetup.upper(source.substring(source.indexOf(':') + 1));
	}

	static String sourceKind(String source) {
		if (!StringUtils.hasText(source) || !source.contains(":")) {
			return "";
		}
		return ProductionSetup.upper(source.substring(0, source.indexOf(':')));
	}
}
