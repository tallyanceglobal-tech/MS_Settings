package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.service.CurrentUserService;
import com.deviris.mssettings.service.ProductionService;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.impl.ProductionSetup.Column;
import com.deviris.mssettings.service.impl.ProductionSetup.ModuleSetup;
import com.deviris.mssettings.service.impl.ProductionSetup.Stage;
import com.deviris.mssettings.service.impl.TableSchemaService.TableSchema;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.deviris.mssettings.service.impl.ProductionFormulas.num;
import static com.deviris.mssettings.service.impl.ProductionFormulas.positive;
import static com.deviris.mssettings.service.impl.ProductionFormulas.round;

@Service
public class ProductionServiceImpl implements ProductionService {

	private static final String CHANGE_LOG = "production_change_log";
	private static final String BUILDING = "attribute2_v";
	private static final String YES = "Y";
	private static final String NO = "N";
	private static final String RA_PLACEHOLDER = "RA.NO";
	private static final String KEY_FILTER = " AND COALESCE(TRIM(drawing_no), '') = ? AND UPPER(TRIM(COALESCE(mark_no, ''))) = ?";
	private static final String LINE_SQL = """
			SELECT l.line_id, l.order_id, l.line_number, l.line_type, l.line_type_desc, l.uom, l.data_module,
			       l.target_line_id, h.order_number
			FROM order_lines_all l
			LEFT JOIN order_header_all h ON h.order_id = l.order_id
			WHERE l.tenant_id = ?
			""";
	private static final Set<String> NOT_COPIED = Set.of(
			"ra_no", "remarks", "marked_qty", "mark_weight", "total_marked_wgt", "target_line_id", "edited_flag",
			"source_entry_id", "move_to_module", "line_id", "order_id", "file_data");

	private final JdbcTemplate jdbcTemplate;
	private final ProductionSetup setup;
	private final ProductionStore store;
	private final RoleAccessService roleAccessService;
	private final CurrentUserService currentUserService;
	private final ProductionCache cache;

	public ProductionServiceImpl(
			JdbcTemplate jdbcTemplate,
			ProductionSetup setup,
			ProductionStore store,
			RoleAccessService roleAccessService,
			CurrentUserService currentUserService,
			ProductionCache cache) {
		this.cache = cache;
		this.jdbcTemplate = jdbcTemplate;
		this.setup = setup;
		this.store = store;
		this.roleAccessService = roleAccessService;
		this.currentUserService = currentUserService;
	}

	record Line(
			Long lineId,
			Long orderId,
			String lineNumber,
			String serviceCode,
			String serviceDesc,
			String uom,
			String dataModule,
			Long targetLineId,
			String workOrder) {

		String service() {
			return StringUtils.hasText(serviceDesc) ? serviceDesc : serviceCode;
		}

		String label(String moduleName) {
			List<String> parts = new ArrayList<>();
			if (StringUtils.hasText(lineNumber)) {
				parts.add(lineNumber);
			}
			parts.add(StringUtils.hasText(service()) ? service() : "Line " + lineId);
			if (StringUtils.hasText(moduleName)) {
				parts.add(moduleName);
			}
			return String.join(" · ", parts);
		}
	}

	private record MarkKey(String building, String drawing, String mark) {

		String drawingKey() {
			return drawing == null ? "" : drawing.trim();
		}

		String markKey() {
			return mark == null ? "" : mark.trim().toUpperCase(Locale.ROOT);
		}
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> workOrders(String search, List<Long> clientIds, Integer page, Integer size) {
		Long tenantId = tenant();
		List<String> modules = configuredModules(tenantId);
		if (modules.isEmpty()) {
			return page(List.of(), page, size);
		}
		List<Object> args = new ArrayList<>();
		args.add(tenantId);
		args.add(tenantId);
		args.addAll(modules);
		StringBuilder sql = new StringBuilder("""
				SELECT h.* FROM order_header_all h
				WHERE h.tenant_id = ?
				  AND EXISTS (SELECT 1 FROM order_lines_all l
				              WHERE l.order_id = h.order_id AND l.tenant_id = ? AND UPPER(l.data_module) IN (""")
				.append(placeholders(modules.size())).append("))");
		List<Long> clients = clientIds == null ? List.of() : clientIds.stream().filter(Objects::nonNull).distinct().toList();
		if (!clients.isEmpty()) {
			sql.append(" AND h.bill_to_customer_id IN (").append(placeholders(clients.size())).append(")");
			args.addAll(clients);
		}
		if (StringUtils.hasText(search)) {
			sql.append(" AND CAST(h.order_number AS varchar) ILIKE ?");
			args.add("%" + search.trim() + "%");
		}
		sql.append(" ORDER BY h.order_id DESC");
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> header : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
			String number = text(header.get("order_number"));
			String name = text(header.get("work_order_name"));
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("orderId", header.get("order_id"));
			row.put("workOrder", number);
			row.put("workOrderName", name);
			row.put("label", StringUtils.hasText(name) ? number + " · " + name : number);
			rows.add(row);
		}
		return page(rows, page, size);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> services(Long orderId, Integer page, Integer size) {
		if (orderId == null) {
			return page(List.of(), page, size);
		}
		Long tenantId = tenant();
		Map<String, ModuleSetup> modules = setup.modules(tenantId);
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Line line : orderLines(orderId, tenantId)) {
			ModuleSetup module = modules.get(ProductionSetup.upper(line.dataModule()));
			if (module == null || !module.configured()) {
				continue;
			}
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("lineId", line.lineId());
			row.put("label", line.label(module.name()));
			row.put("lineNumber", line.lineNumber());
			row.put("serviceCode", line.serviceCode());
			row.put("serviceDescription", line.service());
			row.put("uom", line.uom());
			row.put("dataModule", module.code());
			row.put("moduleName", module.name());
			rows.add(row);
		}
		return page(rows, page, size);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> uoms(Long lineId) {
		if (lineId == null) {
			return page(List.of(), 1, null);
		}
		Long tenantId = tenant();
		Line line = line(lineId, tenantId);
		List<Map<String, Object>> rows = new ArrayList<>();
		if (StringUtils.hasText(line.uom())) {
			String code = line.uom().trim().toUpperCase(Locale.ROOT);
			String meaning = setup.uomMeaning(code, tenantId);
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("uom", code);
			row.put("label", meaning.equalsIgnoreCase(code) ? code : code + " · " + meaning);
			row.put("uomKind", setup.uomKind(code, tenantId));
			rows.add(row);
		}
		return page(rows, 1, null);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> raNumbers(Long lineId, String scope) {
		if (lineId == null) {
			return page(List.of(), 1, null);
		}
		Long tenantId = tenant();
		Line line = line(lineId, tenantId);
		ModuleSetup module = configuredModule(line, tenantId);
		String table = module.fabrication() ? module.qtyLogTable() : module.productionTable();
		TableSchema schema = store.schema(table);
		Set<String> seen = new LinkedHashSet<>();
		for (Map<String, Object> row : jdbcTemplate.queryForList(
				"SELECT ra_no FROM " + TableSchemaService.quote(table)
						+ " WHERE line_id = ? AND tenant_id = ? AND ra_no IS NOT NULL GROUP BY ra_no ORDER BY MAX("
						+ TableSchemaService.quote(schema.idColumn()) + ") DESC",
				lineId, tenantId)) {
			seen.add(text(row.get("ra_no")));
		}
		if ("ENTRY".equalsIgnoreCase(text(scope)) && !module.fabrication() && StringUtils.hasText(module.sourceTable())) {
			TableSchema pool = store.schema(module.sourceTable());
			for (Map<String, Object> row : jdbcTemplate.queryForList(
					"SELECT * FROM " + TableSchemaService.quote(pool.tableName())
							+ " WHERE line_id = ? AND tenant_id = ? ORDER BY " + TableSchemaService.quote(pool.idColumn()) + " DESC",
					lineId, tenantId)) {
				String ra = poolRa(row);
				if (StringUtils.hasText(ra)) {
					seen.add(ra);
				}
			}
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		for (String ra : seen) {
			if (StringUtils.hasText(ra)) {
				rows.add(Map.of("raNo", ra));
			}
		}
		return page(rows, 1, null);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> fabricationSections(Long lineId, String search, Integer page, Integer size) {
		if (lineId == null) {
			return page(List.of(), page, size);
		}
		Long tenantId = tenant();
		Line line = line(lineId, tenantId);
		ModuleSetup module = fabricationModule(line, tenantId);
		if (!StringUtils.hasText(module.sectionMasterTable())) {
			return page(List.of(), page, size);
		}
		String table = module.sectionMasterTable();
		List<Map<String, Object>> all = cache.sections(tenantId, table, () -> loadSections(table, tenantId));
		String query = StringUtils.hasText(search) ? search.trim().toLowerCase(Locale.ROOT) : null;
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : all) {
			if (query == null || text(row.get("code")).toLowerCase(Locale.ROOT).contains(query)
					|| text(row.get("name")).toLowerCase(Locale.ROOT).contains(query)) {
				rows.add(row);
			}
		}
		return page(rows, page, size == null ? 50 : size);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> fabricationPreview(Map<String, Object> body) {
		Long tenantId = tenant();
		Map<String, Object> request = body == null ? Map.of() : body;
		Line line = line(asLong(request.get("lineId")), tenantId);
		ModuleSetup module = fabricationModule(line, tenantId);
		String kind = setup.uomKind(line.uom(), tenantId);
		MarkKey key = new MarkKey(null, text(request.get("drawingNo")), requireText(request.get("markNo"), "Mark No"));
		TableSchema source = store.schema(module.sourceTable());
		List<Map<String, Object>> sourceRows = sourceRows(module, source, line, key, tenantId, false);
		if (sourceRows.isEmpty()) {
			throw new ResourceNotFoundException("Mark " + key.mark() + " has no drawing entry rows.");
		}
		List<Column> columns = bomColumns(module, kind, tenantId);
		Map<String, Column> editable = new LinkedHashMap<>();
		for (Column column : columns) {
			if (column.editable()) {
				editable.put(column.field(), column);
			}
		}
		Map<String, Map<String, Object>> requested = new HashMap<>();
		for (Map<String, Object> item : asMaps(request.get("rows"))) {
			requested.put(String.valueOf(asLong(item.get("entryId"))), asMap(item.get("values")));
		}
		List<Map<String, Object>> computed = new ArrayList<>();
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> src : sourceRows) {
			String id = String.valueOf(src.get(source.idColumn()));
			Map<String, Object> out = new LinkedHashMap<>(src);
			Map<String, Object> values = requested.getOrDefault(id, Map.of());
			List<String> changes = applyEdits(out, src, source, values, editable, module, tenantId);
			if (!changes.isEmpty()) {
				ProductionFormulas.recompute(out, kind);
			}
			computed.add(out);
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("entryId", src.get(source.idColumn()));
			for (Column column : columns) {
				String db = ProductionFormulas.snake(column.field());
				if (out.containsKey(db)) {
					row.put(column.field(), out.get(db));
				}
			}
			row.put("changes", changes);
			row.put("previousSectionName", sectionChanged(src, out) ? src.get("session_name") : null);
			rows.add(row);
		}
		BigDecimal markWeight = ProductionFormulas.markWeight(computed, kind);
		Object rawQty = request.get("qty");
		BigDecimal qty = rawQty == null || String.valueOf(rawQty).isBlank() ? BigDecimal.ZERO : num(rawQty);
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("rows", rows);
		result.put("markWeight", markWeight);
		result.put("totalWeight", round(markWeight.multiply(qty)));
		return result;
	}

	private List<Map<String, Object>> loadSections(String table, Long tenantId) {
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : jdbcTemplate.queryForList(
				"SELECT code, MAX(name) AS name, MAX(wgt) AS wgt FROM " + TableSchemaService.quote(table)
						+ " WHERE (tenant_id = ? OR tenant_id IS NULL) AND COALESCE(TRIM(code), '') <> ''"
						+ " GROUP BY code ORDER BY code",
				tenantId)) {
			String code = text(row.get("code"));
			String name = text(row.get("name"));
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("code", code);
			out.put("name", name);
			out.put("wgt", row.get("wgt"));
			out.put("label", StringUtils.hasText(name) ? code + " · " + name : code);
			rows.add(out);
		}
		return rows;
	}

	private static boolean sectionChanged(Map<String, Object> src, Map<String, Object> out) {
		return !ProductionFormulas.same(src.get("line_type"), out.get("line_type"))
				&& StringUtils.hasText(text(src.get("session_name")))
				&& !ProductionFormulas.same(src.get("session_name"), out.get("session_name"));
	}

	private static String poolRa(Map<String, Object> row) {
		String ra = text(row.get("ra_no"));
		String lot = text(row.get("lot_number"));
		if (StringUtils.hasText(lot) && (!StringUtils.hasText(ra) || RA_PLACEHOLDER.equalsIgnoreCase(ra.trim()))) {
			return lot;
		}
		return ra;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> lineContext(Long lineId) {
		Long tenantId = tenant();
		Line line = line(lineId, tenantId);
		return context(line, configuredModule(line, tenantId), tenantId);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> records(Long lineId, String raNo) {
		Long tenantId = tenant();
		Line line = line(lineId, tenantId);
		ModuleSetup module = configuredModule(line, tenantId);
		String kind = setup.uomKind(line.uom(), tenantId);
		List<Object> args = new ArrayList<>(List.of(lineId, tenantId));
		String raFilter = "";
		if (StringUtils.hasText(raNo)) {
			raFilter = " AND ra_no = ?";
			args.add(raNo.trim());
		}
		String sql;
		if (module.fabrication()) {
			sql = "SELECT ra_no, NULL AS source_ra_no, MAX(building_name) AS building_name, drawing_no, mark_no,"
					+ " SUM(updated_marked_qty) AS qty, MAX(mark_weight) AS mark_weight, SUM(total_marked_wgt) AS total_weight,"
					+ " STRING_AGG(DISTINCT NULLIF(remarks, ''), '; ') AS remarks FROM "
					+ TableSchemaService.quote(module.qtyLogTable());
		} else {
			sql = "SELECT ra_no, STRING_AGG(DISTINCT source_ra_no, ', ') AS source_ra_no, MAX(building_name) AS building_name,"
					+ " drawing_no, mark_no, SUM(mark_qty) AS qty, MAX(mark_weight) AS mark_weight,"
					+ " SUM(total_mark_weight) AS total_weight, STRING_AGG(DISTINCT NULLIF(remarks, ''), '; ') AS remarks FROM "
					+ TableSchemaService.quote(module.productionTable());
		}
		sql += " WHERE line_id = ? AND tenant_id = ?" + raFilter
				+ " GROUP BY ra_no, drawing_no, mark_no ORDER BY ra_no, drawing_no, mark_no";
		List<Map<String, Object>> rows = new ArrayList<>();
		BigDecimal qty = BigDecimal.ZERO;
		BigDecimal weight = BigDecimal.ZERO;
		for (Map<String, Object> row : jdbcTemplate.queryForList(sql, args.toArray())) {
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("raNo", row.get("ra_no"));
			out.put("sourceRaNo", row.get("source_ra_no"));
			out.put("buildingName", row.get("building_name"));
			out.put("drawingNo", row.get("drawing_no"));
			out.put("markNo", row.get("mark_no"));
			out.put("qty", round(num(row.get("qty"))));
			out.put("markWeight", round(num(row.get("mark_weight"))));
			out.put("totalWeight", round(num(row.get("total_weight"))));
			out.put("status", module.statusLabel());
			out.put("remarks", row.get("remarks"));
			qty = qty.add(num(row.get("qty")));
			weight = weight.add(num(row.get("total_weight")));
			rows.add(out);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("line", context(line, module, tenantId));
		result.put("columns", columnMaps(setup.columns(module.code(), kind, tenantId, "PROD_LIST")));
		result.put("rows", rows);
		result.put("totals", Map.of("marks", rows.size(), "qty", round(qty), "totalWeight", round(weight)));
		return result;
	}

	@Override
	@Transactional
	public Map<String, Object> deleteRecord(Long lineId, String raNo, String drawingNo, String markNo) {
		Long tenantId = tenant();
		Long userId = user();
		Line line = line(lineId, tenantId);
		ModuleSetup module = configuredModule(line, tenantId);
		String ra = requireRa(raNo);
		MarkKey key = new MarkKey(null, drawingNo, requireText(markNo, "Mark No"));
		BigDecimal qty;
		String building;
		if (module.fabrication()) {
			Map<String, Object> sum = jdbcTemplate.queryForMap(
					"SELECT COUNT(*) AS cnt, COALESCE(SUM(updated_marked_qty), 0) AS qty, MAX(building_name) AS building FROM "
							+ TableSchemaService.quote(module.qtyLogTable())
							+ " WHERE line_id = ? AND tenant_id = ? AND ra_no = ?" + KEY_FILTER,
					lineId, tenantId, ra, key.drawingKey(), key.markKey());
			if (num(sum.get("cnt")).signum() == 0) {
				throw new ResourceNotFoundException("Production record not found.");
			}
			qty = num(sum.get("qty"));
			building = text(sum.get("building"));
			reverseHandOver(line, ra, key, qty, tenantId, userId);
			jdbcTemplate.update("DELETE FROM " + TableSchemaService.quote(module.productionTable())
					+ " WHERE line_id = ? AND tenant_id = ? AND ra_no = ?" + KEY_FILTER,
					lineId, tenantId, ra, key.drawingKey(), key.markKey());
			jdbcTemplate.update("DELETE FROM " + TableSchemaService.quote(module.qtyLogTable())
					+ " WHERE line_id = ? AND tenant_id = ? AND ra_no = ?" + KEY_FILTER,
					lineId, tenantId, ra, key.drawingKey(), key.markKey());
		} else {
			TableSchema production = store.schema(module.productionTable());
			TableSchema pool = store.schema(module.sourceTable());
			List<Map<String, Object>> rows = jdbcTemplate.queryForList(
					"SELECT * FROM " + TableSchemaService.quote(module.productionTable())
							+ " WHERE line_id = ? AND tenant_id = ? AND ra_no = ?" + KEY_FILTER + " FOR UPDATE",
					lineId, tenantId, ra, key.drawingKey(), key.markKey());
			if (rows.isEmpty()) {
				throw new ResourceNotFoundException("Production record not found.");
			}
			qty = BigDecimal.ZERO;
			building = null;
			for (Map<String, Object> row : rows) {
				qty = qty.add(num(row.get("mark_qty")));
				building = building == null ? text(row.get("building_name")) : building;
			}
			reverseHandOver(line, ra, key, qty, tenantId, userId);
			for (Map<String, Object> row : rows) {
				Object poolId = row.get("source_pool_id");
				if (poolId != null) {
					List<Map<String, Object>> poolRows = jdbcTemplate.queryForList(
							"SELECT * FROM " + TableSchemaService.quote(pool.tableName()) + " WHERE "
									+ TableSchemaService.quote(pool.idColumn()) + " = ? AND tenant_id = ? FOR UPDATE",
							poolId, tenantId);
					if (!poolRows.isEmpty()) {
						Map<String, Object> poolRow = poolRows.get(0);
						BigDecimal assigned = num(poolRow.get("assigned_qty")).subtract(num(row.get("mark_qty"))).max(BigDecimal.ZERO);
						Map<String, Object> change = new LinkedHashMap<>();
						change.put("assigned_qty", round(assigned));
						change.put("remaining_qty", round(num(poolRow.get("mark_qty")).subtract(assigned)));
						store.update(pool, poolId, change, userId);
					}
				}
				store.delete(production, row.get(production.idColumn()));
			}
		}
		log("DELETE", line, module, module.productionTable(), null, new MarkKey(building, key.drawing(), key.mark()),
				ra, qty, "Deleted production of mark " + key.mark() + " in RA " + ra, tenantId, userId);
		cache.productionChanged(tenantId);
		return Map.of("deleted", true, "qty", round(qty));
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> fabricationMarks(Long lineId) {
		Long tenantId = tenant();
		Line line = line(lineId, tenantId);
		ModuleSetup module = fabricationModule(line, tenantId);
		String kind = setup.uomKind(line.uom(), tenantId);
		Map<String, BigDecimal> produced = producedByMark(module, lineId, tenantId);
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : jdbcTemplate.queryForList(
				"SELECT MAX(" + BUILDING + ") AS building_name, COALESCE(TRIM(drawing_no), '') AS drawing_no,"
						+ " UPPER(TRIM(mark_no)) AS mark_no, MAX(marked_qty) AS marked_qty, MAX(mark_weight) AS mark_weight,"
						+ " MAX(total_marked_wgt) AS total_weight, COUNT(*) AS bom_rows FROM "
						+ TableSchemaService.quote(module.sourceTable())
						+ " WHERE line_id = ? AND tenant_id = ? AND COALESCE(TRIM(mark_no), '') <> ''"
						+ " GROUP BY COALESCE(TRIM(drawing_no), ''), UPPER(TRIM(mark_no)) ORDER BY 2, 3",
				lineId, tenantId)) {
			BigDecimal markedQty = num(row.get("marked_qty"));
			BigDecimal done = produced.getOrDefault(text(row.get("drawing_no")) + "|" + text(row.get("mark_no")), BigDecimal.ZERO);
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("buildingName", row.get("building_name"));
			out.put("drawingNo", row.get("drawing_no"));
			out.put("markNo", row.get("mark_no"));
			out.put("markedQty", round(markedQty));
			out.put("producedQty", round(done));
			out.put("remainingQty", round(markedQty.subtract(done).max(BigDecimal.ZERO)));
			out.put("markWeight", round(num(row.get("mark_weight"))));
			out.put("totalWeight", round(num(row.get("total_weight"))));
			out.put("bomRows", row.get("bom_rows"));
			rows.add(out);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("line", context(line, module, tenantId));
		result.put("columns", columnMaps(setup.columns(module.code(), kind, tenantId, "PROD_MARK")));
		result.put("rows", rows);
		return result;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> fabricationBom(Long lineId, String drawingNo, String markNo) {
		Long tenantId = tenant();
		Line line = line(lineId, tenantId);
		ModuleSetup module = fabricationModule(line, tenantId);
		String kind = setup.uomKind(line.uom(), tenantId);
		MarkKey key = new MarkKey(null, drawingNo, requireText(markNo, "Mark No"));
		TableSchema source = store.schema(module.sourceTable());
		List<Map<String, Object>> sourceRows = sourceRows(module, source, line, key, tenantId, false);
		if (sourceRows.isEmpty()) {
			throw new ResourceNotFoundException("Mark " + key.mark() + " has no drawing entry rows.");
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : sourceRows) {
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("entryId", row.get(source.idColumn()));
			for (Map.Entry<String, Object> entry : row.entrySet()) {
				String column = entry.getKey();
				if (ProductionStore.isAudit(column) || "bytea".equalsIgnoreCase(dataType(source, column))) {
					continue;
				}
				out.put(ProductionFormulas.camel(column), entry.getValue());
			}
			rows.add(out);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("line", context(line, module, tenantId));
		result.put("columns", columnMaps(bomColumns(module, kind, tenantId)));
		result.put("stages", stageMaps(setup.stages(module.code(), tenantId)));
		result.put("mark", markSummary(module, line, key, sourceRows, tenantId));
		result.put("rows", rows);
		return result;
	}

	@Override
	@Transactional
	public Map<String, Object> deleteBomRow(Long lineId, Long entryId) {
		Long tenantId = tenant();
		Long userId = user();
		Line line = line(lineId, tenantId);
		ModuleSetup module = fabricationModule(line, tenantId);
		if (entryId == null) {
			throw new InvalidRequestException("Please select a row to delete.");
		}
		TableSchema source = store.schema(module.sourceTable());
		List<Map<String, Object>> found = jdbcTemplate.queryForList(
				"SELECT * FROM " + TableSchemaService.quote(source.tableName()) + " WHERE "
						+ TableSchemaService.quote(source.idColumn()) + " = ? AND line_id = ? AND tenant_id = ? FOR UPDATE",
				entryId, lineId, tenantId);
		if (found.isEmpty()) {
			throw new ResourceNotFoundException("Drawing entry row not found.");
		}
		Map<String, Object> row = found.get(0);
		String kind = setup.uomKind(line.uom(), tenantId);
		MarkKey key = new MarkKey(text(row.get(BUILDING)), text(row.get("drawing_no")), text(row.get("mark_no")));
		String details = "Deleted BOM row: " + describe(row, bomColumns(module, kind, tenantId));
		store.delete(source, entryId);
		List<Map<String, Object>> siblings = sourceRows(module, source, line, key, tenantId, true);
		BigDecimal markWeight = ProductionFormulas.markWeight(siblings, kind);
		for (Map<String, Object> sibling : siblings) {
			Map<String, Object> change = new LinkedHashMap<>();
			change.put("mark_weight", markWeight);
			change.put("total_marked_wgt", round(markWeight.multiply(num(sibling.get("marked_qty")))));
			if (!ProductionSetup.WEIGHT.equals(kind)) {
				change.put("total_item_weight", markWeight);
			}
			store.update(source, sibling.get(source.idColumn()), change, userId);
		}
		log("DELETE", line, module, module.sourceTable(), entryId, key, null, null, details, tenantId, userId);
		cache.productionChanged(tenantId);
		return Map.of("deleted", true, "markWeight", markWeight);
	}

	@Override
	@Transactional
	public Map<String, Object> submitFabrication(Map<String, Object> body) {
		Long tenantId = tenant();
		Long userId = user();
		Map<String, Object> request = body == null ? Map.of() : body;
		Line line = line(asLong(request.get("lineId")), tenantId);
		ModuleSetup module = fabricationModule(line, tenantId);
		String ra = requireRa(request.get("raNo"));
		String kind = setup.uomKind(line.uom(), tenantId);
		List<Stage> stages = setup.stages(module.code(), tenantId);
		TableSchema source = store.schema(module.sourceTable());
		TableSchema production = store.schema(module.productionTable());
		TableSchema qtyLog = store.schema(module.qtyLogTable());
		for (Stage stage : stages) {
			if (!production.hasColumn(stage.column())) {
				throw new InvalidRequestException("Stage " + stage.label() + " has no column " + stage.column()
						+ " in " + production.tableName() + ".");
			}
		}
		Map<String, Column> editable = new LinkedHashMap<>();
		for (Column column : bomColumns(module, kind, tenantId)) {
			if (column.editable()) {
				editable.put(column.field(), column);
			}
		}
		List<Map<String, Object>> marks = asMaps(request.get("marks"));
		if (marks.isEmpty()) {
			throw new InvalidRequestException("Select at least one mark to submit.");
		}
		String movedTo = null;
		int savedRows = 0;
		for (Map<String, Object> mark : marks) {
			MarkKey key = new MarkKey(null, text(mark.get("drawingNo")), requireText(mark.get("markNo"), "Mark No"));
			List<Map<String, Object>> sourceRows = sourceRows(module, source, line, key, tenantId, true);
			if (sourceRows.isEmpty()) {
				throw new InvalidRequestException("Mark " + key.mark() + " has no drawing entry rows.");
			}
			Map<String, Object> summary = markSummary(module, line, key, sourceRows, tenantId);
			BigDecimal markedQty = num(summary.get("markedQty"));
			BigDecimal remaining = num(summary.get("remainingQty"));
			if (!positive(markedQty)) {
				throw new InvalidRequestException("Mark " + key.mark() + " has no Mark Qty. Set it in Line Drawing Entry first.");
			}
			BigDecimal qty = mark.get("qty") == null || String.valueOf(mark.get("qty")).isBlank()
					? remaining : num(mark.get("qty"));
			if (!positive(qty)) {
				throw new InvalidRequestException("Enter a Mark Qty above 0 for mark " + key.mark() + ".");
			}
			if (qty.compareTo(remaining) > 0) {
				throw new InvalidRequestException("Mark " + key.mark() + " has only " + ProductionFormulas.display(remaining)
						+ " left to produce.");
			}
			Map<String, Map<String, Object>> sourceById = new HashMap<>();
			for (Map<String, Object> row : sourceRows) {
				sourceById.put(String.valueOf(row.get(source.idColumn())), row);
			}
			List<Map<String, Object>> requestRows = asMaps(mark.get("rows"));
			if (requestRows.isEmpty()) {
				throw new InvalidRequestException("Mark " + key.mark() + " has no rows to submit.");
			}
			String building = null;
			boolean anyStage = false;
			List<Map<String, Object>> outRows = new ArrayList<>();
			List<String> rowChanges = new ArrayList<>();
			for (Map<String, Object> requestRow : requestRows) {
				Map<String, Object> src = sourceById.get(String.valueOf(asLong(requestRow.get("entryId"))));
				if (src == null) {
					throw new InvalidRequestException("A row of mark " + key.mark() + " is no longer in the drawing entry. Search again.");
				}
				building = building == null ? text(src.get(BUILDING)) : building;
				Map<String, Object> out = copySource(src, source, production, stages);
				List<String> changes = applyEdits(out, src, source, asMap(requestRow.get("values")), editable, module, tenantId);
				if (!changes.isEmpty()) {
					ProductionFormulas.recompute(out, kind);
				}
				anyStage |= applyStages(out, stages, asMap(requestRow.get("stages")));
				String userRemarks = text(requestRow.get("remarks"));
				if (!StringUtils.hasText(userRemarks) && sectionChanged(src, out)) {
					userRemarks = text(src.get("session_name"));
				}
				if (!changes.isEmpty()) {
					rowChanges.add(String.valueOf(src.get(source.idColumn())) + ": " + String.join("; ", changes));
				}
				out.put("remarks", StringUtils.hasText(userRemarks) ? userRemarks.trim() : null);
				out.put("edited_flag", changes.isEmpty() ? NO : YES);
				out.put("source_entry_id", src.get(source.idColumn()));
				outRows.add(out);
			}
			if (!stages.isEmpty() && !anyStage) {
				throw new InvalidRequestException("Tick at least one stage for mark " + key.mark() + ".");
			}
			BigDecimal markWeight = ProductionFormulas.markWeight(outRows, kind);
			BigDecimal totalWeight = round(markWeight.multiply(qty));
			Line target = line.targetLineId() == null ? null : findLine(line.targetLineId(), tenantId);
			MarkKey full = new MarkKey(building, key.drawing(), key.mark());
			for (Map<String, Object> out : outRows) {
				out.put("line_id", line.lineId());
				out.put("order_id", line.orderId());
				out.put("work_order", line.workOrder());
				out.put("service_desc", line.service());
				out.put("data_module", module.name());
				out.put("uom", StringUtils.hasText(line.uom()) ? line.uom() : out.get("uom"));
				out.put("building_name", building);
				out.put("ra_no", ra);
				out.put("marked_qty", qty);
				out.put("mark_weight", markWeight);
				out.put("total_marked_wgt", totalWeight);
				out.put("target_line_id", line.targetLineId());
				out.put("move_to_module", target == null ? null : ProductionSetup.upper(target.dataModule()));
				store.insert(production, out, tenantId, userId);
				savedRows++;
			}
			Object drawingEntryId = outRows.stream().map(row -> asLong(row.get("source_entry_id")))
					.filter(Objects::nonNull).min(Long::compare).orElse(null);
			String markRemarks = text(mark.get("remarks"));
			Map<String, Object> logRow = new LinkedHashMap<>();
			logRow.put("drawing_entry_id", drawingEntryId);
			logRow.put("line_id", line.lineId());
			logRow.put("order_id", line.orderId());
			logRow.put("work_order", line.workOrder());
			logRow.put("service_desc", line.service());
			logRow.put("building_name", building);
			logRow.put("drawing_no", key.drawingKey());
			logRow.put("mark_no", key.markKey());
			logRow.put("ra_no", ra);
			logRow.put("original_marked_qty", markedQty);
			logRow.put("updated_marked_qty", qty);
			logRow.put("difference_qty", round(markedQty.subtract(qty)));
			logRow.put("diff_drawing_marked_qty", round(remaining.subtract(qty)));
			logRow.put("mark_weight", markWeight);
			logRow.put("total_marked_wgt", totalWeight);
			logRow.put("remarks", StringUtils.hasText(markRemarks) ? markRemarks : null);
			store.insert(qtyLog, logRow, tenantId, userId);
			for (String change : rowChanges) {
				log("EDIT", line, module, module.productionTable(), null, full, ra, qty, "Row " + change, tenantId, userId);
			}
			log("SUBMIT", line, module, module.productionTable(), null, full, ra, qty,
					"Produced " + ProductionFormulas.display(qty) + " of " + ProductionFormulas.display(markedQty), tenantId, userId);
			String handedTo = handOver(line, module, ra, full, markWeight, qty, drawingEntryId, tenantId, userId);
			movedTo = handedTo == null ? movedTo : handedTo;
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("raNo", ra);
		result.put("marks", marks.size());
		result.put("rows", savedRows);
		result.put("movedTo", movedTo);
		cache.productionChanged(tenantId);
		return result;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> stagePool(Long lineId) {
		Long tenantId = tenant();
		Line line = line(lineId, tenantId);
		ModuleSetup module = stageModule(line, tenantId);
		String kind = setup.uomKind(line.uom(), tenantId);
		TableSchema pool = store.schema(module.sourceTable());
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : jdbcTemplate.queryForList(
				"SELECT * FROM " + TableSchemaService.quote(pool.tableName())
						+ " WHERE line_id = ? AND tenant_id = ? ORDER BY drawing_no, mark_no, "
						+ TableSchemaService.quote(pool.idColumn()),
				lineId, tenantId)) {
			BigDecimal markQty = num(row.get("mark_qty"));
			BigDecimal assigned = num(row.get("assigned_qty"));
			BigDecimal remaining = markQty.subtract(assigned);
			if (!positive(remaining)) {
				continue;
			}
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("poolId", row.get(pool.idColumn()));
			out.put("buildingName", row.get("building_name"));
			out.put("drawingNo", row.get("drawing_no"));
			out.put("raNo", poolRa(row));
			out.put("markNo", row.get("mark_no"));
			out.put("markWeight", round(num(row.get("mark_weight"))));
			out.put("markQty", round(markQty));
			out.put("assignedQty", round(assigned));
			out.put("remainingQty", round(remaining));
			out.put("totalWeight", round(num(row.get("mark_weight")).multiply(remaining)));
			out.put("sourceModule", row.get("source_module"));
			rows.add(out);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("line", context(line, module, tenantId));
		result.put("columns", columnMaps(setup.columns(module.code(), kind, tenantId, "PROD_POOL")));
		result.put("rows", rows);
		return result;
	}

	@Override
	@Transactional
	public Map<String, Object> submitStage(Map<String, Object> body) {
		Long tenantId = tenant();
		Long userId = user();
		Map<String, Object> request = body == null ? Map.of() : body;
		Line line = line(asLong(request.get("lineId")), tenantId);
		ModuleSetup module = stageModule(line, tenantId);
		String ra = requireRa(request.get("raNo"));
		TableSchema pool = store.schema(module.sourceTable());
		TableSchema production = store.schema(module.productionTable());
		String movedTo = null;
		int count = 0;
		BigDecimal total = BigDecimal.ZERO;
		for (Map<String, Object> item : asMaps(request.get("items"))) {
			Object rawQty = item.get("qty");
			if (rawQty == null || String.valueOf(rawQty).isBlank()) {
				continue;
			}
			BigDecimal qty = parseNumber(rawQty, "Qty");
			if (qty.signum() == 0) {
				continue;
			}
			if (qty.signum() < 0) {
				throw new InvalidRequestException("Qty cannot be below 0.");
			}
			Long poolId = asLong(item.get("poolId"));
			List<Map<String, Object>> found = jdbcTemplate.queryForList(
					"SELECT * FROM " + TableSchemaService.quote(pool.tableName()) + " WHERE "
							+ TableSchemaService.quote(pool.idColumn()) + " = ? AND line_id = ? AND tenant_id = ? FOR UPDATE",
					poolId, line.lineId(), tenantId);
			if (found.isEmpty()) {
				throw new InvalidRequestException("A mark is no longer available for " + module.name() + ". Search again.");
			}
			Map<String, Object> row = found.get(0);
			BigDecimal markQty = num(row.get("mark_qty"));
			BigDecimal assigned = num(row.get("assigned_qty"));
			BigDecimal left = markQty.subtract(assigned);
			String markNo = text(row.get("mark_no"));
			if (qty.compareTo(left) > 0) {
				throw new InvalidRequestException("Mark " + markNo + " has only " + ProductionFormulas.display(left) + " left.");
			}
			BigDecimal newAssigned = assigned.add(qty);
			BigDecimal markWeight = num(row.get("mark_weight"));
			List<Map<String, Object>> existing = jdbcTemplate.queryForList(
					"SELECT * FROM " + TableSchemaService.quote(production.tableName())
							+ " WHERE line_id = ? AND tenant_id = ? AND source_pool_id = ? AND ra_no = ? FOR UPDATE",
					line.lineId(), tenantId, poolId, ra);
			if (!existing.isEmpty()) {
				Map<String, Object> current = existing.get(0);
				BigDecimal newQty = num(current.get("mark_qty")).add(qty);
				Map<String, Object> change = new LinkedHashMap<>();
				change.put("mark_qty", round(newQty));
				change.put("mark_weight", round(markWeight));
				change.put("total_mark_weight", round(markWeight.multiply(newQty)));
				change.put("original_mark_qty", round(markQty));
				change.put("remaining_qty", round(markQty.subtract(newAssigned)));
				store.update(production, current.get(production.idColumn()), change, userId);
			} else {
				Map<String, Object> out = new LinkedHashMap<>();
				out.put("source_pool_id", poolId);
				out.put("drawing_no", row.get("drawing_no"));
				out.put("ra_no", ra);
				out.put("source_ra_no", row.get("ra_no"));
				out.put("mark_no", row.get("mark_no"));
				out.put("mark_weight", round(markWeight));
				out.put("mark_qty", round(qty));
				out.put("total_mark_weight", round(markWeight.multiply(qty)));
				out.put("original_mark_qty", round(markQty));
				out.put("remaining_qty", round(markQty.subtract(newAssigned)));
				out.put("line_id", line.lineId());
				out.put("order_id", line.orderId());
				out.put("work_order", line.workOrder());
				out.put("building_name", row.get("building_name"));
				out.put("project_name", row.get("project_name"));
				out.put("sub_agency_name", row.get("sub_agency_name"));
				out.put("sub_agency_work_order", row.get("sub_agency_work_order"));
				out.put("service_desc", line.service());
				out.put("data_module", module.name());
				out.put("uom", line.uom());
				out.put("parent_line_id", row.get("parent_line_id"));
				out.put("drawing_entry_id", row.get("drawing_entry_id"));
				out.put("source_module", row.get("source_module"));
				store.insert(production, out, tenantId, userId);
			}
			Map<String, Object> poolChange = new LinkedHashMap<>();
			poolChange.put("assigned_qty", round(newAssigned));
			poolChange.put("remaining_qty", round(markQty.subtract(newAssigned)));
			store.update(pool, poolId, poolChange, userId);
			MarkKey key = new MarkKey(text(row.get("building_name")), text(row.get("drawing_no")), markNo);
			log("SUBMIT", line, module, module.productionTable(), poolId, key, ra, qty,
					"Done " + ProductionFormulas.display(qty) + " of " + ProductionFormulas.display(markQty)
							+ " from RA " + text(row.get("ra_no")), tenantId, userId);
			String handedTo = handOver(line, module, ra, key, markWeight, qty, row.get("drawing_entry_id"), tenantId, userId);
			movedTo = handedTo == null ? movedTo : handedTo;
			total = total.add(qty);
			count++;
		}
		if (count == 0) {
			throw new InvalidRequestException("Enter a qty for at least one mark.");
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("raNo", ra);
		result.put("marks", count);
		result.put("qty", round(total));
		result.put("movedTo", movedTo);
		cache.productionChanged(tenantId);
		return result;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> moveTargets(Long orderId, String dataModule, Long lineId, Integer page, Integer size) {
		Long tenantId = tenant();
		Long order = orderId;
		String module = dataModule;
		if (lineId != null) {
			Line line = findLine(lineId, tenantId);
			if (line != null) {
				order = line.orderId();
				module = line.dataModule();
			}
		}
		if (order == null || !StringUtils.hasText(module)) {
			return page(List.of(), page, size);
		}
		List<String> targets = setup.flowTargets(module, tenantId);
		Map<String, ModuleSetup> modules = setup.modules(tenantId);
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Line line : orderLines(order, tenantId)) {
			String code = ProductionSetup.upper(line.dataModule());
			if (!targets.contains(code) || Objects.equals(line.lineId(), lineId)) {
				continue;
			}
			ModuleSetup target = modules.get(code);
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("lineId", line.lineId());
			row.put("label", line.label(target == null ? code : target.name()));
			row.put("lineNumber", line.lineNumber());
			row.put("dataModule", code);
			rows.add(row);
		}
		return page(rows, page, size);
	}

	private String handOver(Line from, ModuleSetup fromModule, String ra, MarkKey key, BigDecimal markWeight,
			BigDecimal qty, Object drawingEntryId, Long tenantId, Long userId) {
		if (from.targetLineId() == null || !positive(qty)) {
			return null;
		}
		Line target = findLine(from.targetLineId(), tenantId);
		if (target == null) {
			throw new InvalidRequestException("The Move To line of " + from.label(null)
					+ " no longer exists. Change Move To on the Products line.");
		}
		if (!Objects.equals(target.orderId(), from.orderId())) {
			throw new InvalidRequestException("Move To must be a line of the same order.");
		}
		ModuleSetup targetModule = setup.module(target.dataModule(), tenantId);
		String targetName = targetModule == null ? text(target.dataModule()) : targetModule.name();
		if (!setup.flowAllowed(from.dataModule(), target.dataModule(), tenantId)) {
			throw new InvalidRequestException("Moving " + fromModule.name() + " to " + targetName
					+ " is not allowed. Change Move To on the Products line.");
		}
		if (targetModule == null || !targetModule.stage()) {
			throw new InvalidRequestException("Production is not set up for " + targetName + ".");
		}
		TableSchema pool = store.schema(targetModule.sourceTable());
		List<Map<String, Object>> existing = pool.hasColumn("parent_line_id")
				? jdbcTemplate.queryForList(
						"SELECT * FROM " + TableSchemaService.quote(pool.tableName())
								+ " WHERE line_id = ? AND tenant_id = ? AND parent_line_id = ? AND ra_no = ?" + KEY_FILTER
								+ " FOR UPDATE",
						target.lineId(), tenantId, from.lineId(), ra, key.drawingKey(), key.markKey())
				: List.of();
		if (!existing.isEmpty()) {
			Map<String, Object> current = existing.get(0);
			BigDecimal newQty = num(current.get("mark_qty")).add(qty);
			Map<String, Object> change = new LinkedHashMap<>();
			change.put("mark_qty", round(newQty));
			change.put("original_mark_qty", round(newQty));
			change.put("mark_weight", round(markWeight));
			change.put("total_mark_weight", round(markWeight.multiply(newQty)));
			change.put("remaining_qty", round(newQty.subtract(num(current.get("assigned_qty")))));
			store.update(pool, current.get(pool.idColumn()), change, userId);
		} else {
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("drawing_no", key.drawingKey());
			out.put("ra_no", ra);
			out.put("mark_no", key.markKey());
			out.put("mark_weight", round(markWeight));
			out.put("mark_qty", round(qty));
			out.put("total_mark_weight", round(markWeight.multiply(qty)));
			out.put("original_mark_qty", round(qty));
			out.put("remaining_qty", round(qty));
			out.put("assigned_qty", BigDecimal.ZERO);
			out.put("line_id", target.lineId());
			out.put("order_id", target.orderId());
			out.put("work_order", target.workOrder());
			out.put("building_name", key.building());
			out.put("service_desc", target.service());
			out.put("data_module", targetModule.name());
			out.put("uom", target.uom());
			out.put("parent_line_id", from.lineId());
			out.put("drawing_entry_id", drawingEntryId);
			out.put("source_module", ProductionSetup.upper(from.dataModule()));
			out.put("prefabricated_flag", NO);
			out.put("remarks", "From " + fromModule.name() + " RA " + ra);
			store.insert(pool, out, tenantId, userId);
		}
		return target.label(targetName);
	}

	private void reverseHandOver(Line from, String ra, MarkKey key, BigDecimal qty, Long tenantId, Long userId) {
		if (!positive(qty)) {
			return;
		}
		Map<String, String> pools = new LinkedHashMap<>();
		for (ModuleSetup module : setup.modules(tenantId).values()) {
			if (module.stage()) {
				pools.putIfAbsent(module.sourceTable(), module.name());
			}
		}
		for (Map.Entry<String, String> entry : pools.entrySet()) {
			TableSchema pool = store.schema(entry.getKey());
			if (!pool.hasColumn("parent_line_id")) {
				continue;
			}
			List<Map<String, Object>> rows = jdbcTemplate.queryForList(
					"SELECT * FROM " + TableSchemaService.quote(pool.tableName())
							+ " WHERE parent_line_id = ? AND tenant_id = ? AND ra_no = ?" + KEY_FILTER
							+ " AND (source_module IS NULL OR UPPER(source_module) = ?) FOR UPDATE",
					from.lineId(), tenantId, ra, key.drawingKey(), key.markKey(), ProductionSetup.upper(from.dataModule()));
			for (Map<String, Object> row : rows) {
				BigDecimal markQty = num(row.get("mark_qty"));
				BigDecimal assigned = num(row.get("assigned_qty"));
				BigDecimal take = qty.min(markQty);
				if (markQty.subtract(assigned).compareTo(take) < 0) {
					throw new InvalidRequestException("Mark " + key.mark() + " is already used in " + entry.getValue() + " ("
							+ ProductionFormulas.display(assigned) + " done). Delete that production first.");
				}
				BigDecimal newQty = markQty.subtract(take);
				if (newQty.signum() <= 0) {
					store.delete(pool, row.get(pool.idColumn()));
				} else {
					Map<String, Object> change = new LinkedHashMap<>();
					change.put("mark_qty", round(newQty));
					change.put("original_mark_qty", round(newQty));
					change.put("total_mark_weight", round(num(row.get("mark_weight")).multiply(newQty)));
					change.put("remaining_qty", round(newQty.subtract(assigned)));
					store.update(pool, row.get(pool.idColumn()), change, userId);
				}
				qty = qty.subtract(take);
				if (qty.signum() <= 0) {
					return;
				}
			}
		}
	}

	private Map<String, Object> copySource(Map<String, Object> src, TableSchema source, TableSchema production, List<Stage> stages) {
		Set<String> skip = new LinkedHashSet<>(NOT_COPIED);
		skip.add(source.idColumn());
		skip.add(production.idColumn());
		for (Stage stage : stages) {
			skip.add(stage.column());
		}
		Map<String, Object> out = new LinkedHashMap<>();
		for (String column : production.columnNames()) {
			if (skip.contains(column) || ProductionStore.isAudit(column) || !source.hasColumn(column)) {
				continue;
			}
			out.put(column, src.get(column));
		}
		return out;
	}

	private List<String> applyEdits(Map<String, Object> out, Map<String, Object> src, TableSchema source,
			Map<String, Object> values, Map<String, Column> editable, ModuleSetup module, Long tenantId) {
		List<String> changes = new ArrayList<>();
		for (Map.Entry<String, Object> entry : values.entrySet()) {
			Column column = editable.get(entry.getKey());
			if (column == null || "remarks".equals(column.field())) {
				continue;
			}
			String dbColumn = ProductionFormulas.snake(column.field());
			if (!source.hasColumn(dbColumn)) {
				continue;
			}
			Object next = ProductionStore.coerce(source.column(dbColumn), entry.getValue());
			Object previous = src.get(dbColumn);
			if (ProductionFormulas.same(previous, next)) {
				continue;
			}
			out.put(dbColumn, next);
			changes.add(column.label() + " " + ProductionFormulas.display(previous) + " → " + ProductionFormulas.display(next));
			if ("line_type".equals(dbColumn)) {
				changes.addAll(applySection(out, src, next, module, tenantId));
			}
		}
		return changes;
	}

	private List<String> applySection(Map<String, Object> out, Map<String, Object> src, Object code, ModuleSetup module, Long tenantId) {
		if (!StringUtils.hasText(module.sectionMasterTable()) || code == null || String.valueOf(code).isBlank()) {
			return List.of();
		}
		List<Map<String, Object>> found = jdbcTemplate.queryForList(
				"SELECT name, wgt FROM " + TableSchemaService.quote(module.sectionMasterTable())
						+ " WHERE UPPER(TRIM(code)) = ? AND (tenant_id = ? OR tenant_id IS NULL) ORDER BY tenant_id NULLS LAST LIMIT 1",
				String.valueOf(code).trim().toUpperCase(Locale.ROOT), tenantId);
		if (found.isEmpty()) {
			throw new InvalidRequestException("Section Code " + code + " is not in the section master.");
		}
		List<String> changes = new ArrayList<>();
		Object name = found.get(0).get("name");
		Object weight = found.get(0).get("wgt");
		if (!ProductionFormulas.same(src.get("session_name"), name)) {
			out.put("session_name", name);
			changes.add("Section Name " + ProductionFormulas.display(src.get("session_name")) + " → " + ProductionFormulas.display(name));
		}
		if (!ProductionFormulas.same(src.get("session_weight"), weight)) {
			out.put("session_weight", weight);
			changes.add("Section Weight " + ProductionFormulas.display(src.get("session_weight")) + " → " + ProductionFormulas.display(weight));
		}
		return changes;
	}

	private static boolean applyStages(Map<String, Object> out, List<Stage> stages, Map<String, Object> ticked) {
		int highest = -1;
		for (int i = 0; i < stages.size(); i++) {
			if (truthy(ticked.get(stages.get(i).code()))) {
				highest = i;
			}
		}
		for (int i = 0; i < stages.size(); i++) {
			out.put(stages.get(i).column(), i <= highest ? YES : NO);
		}
		return highest >= 0;
	}

	private Map<String, Object> markSummary(ModuleSetup module, Line line, MarkKey key, List<Map<String, Object>> rows, Long tenantId) {
		BigDecimal markedQty = BigDecimal.ZERO;
		BigDecimal markWeight = BigDecimal.ZERO;
		String building = null;
		for (Map<String, Object> row : rows) {
			markedQty = markedQty.max(num(row.get("marked_qty")));
			markWeight = markWeight.max(num(row.get("mark_weight")));
			building = building == null ? text(row.get(BUILDING)) : building;
		}
		BigDecimal produced = producedByMark(module, line.lineId(), tenantId)
				.getOrDefault(key.drawingKey() + "|" + key.markKey(), BigDecimal.ZERO);
		Map<String, Object> summary = new LinkedHashMap<>();
		summary.put("buildingName", building);
		summary.put("drawingNo", key.drawingKey());
		summary.put("markNo", key.markKey());
		summary.put("markedQty", round(markedQty));
		summary.put("producedQty", round(produced));
		summary.put("remainingQty", round(markedQty.subtract(produced).max(BigDecimal.ZERO)));
		summary.put("markWeight", round(markWeight));
		return summary;
	}

	private Map<String, BigDecimal> producedByMark(ModuleSetup module, Long lineId, Long tenantId) {
		Map<String, BigDecimal> produced = new HashMap<>();
		for (Map<String, Object> row : jdbcTemplate.queryForList(
				"SELECT COALESCE(TRIM(drawing_no), '') AS d, UPPER(TRIM(mark_no)) AS m, SUM(updated_marked_qty) AS q FROM "
						+ TableSchemaService.quote(module.qtyLogTable())
						+ " WHERE line_id = ? AND tenant_id = ? GROUP BY 1, 2",
				lineId, tenantId)) {
			produced.put(text(row.get("d")) + "|" + text(row.get("m")), num(row.get("q")));
		}
		return produced;
	}

	private List<Map<String, Object>> sourceRows(ModuleSetup module, TableSchema source, Line line, MarkKey key,
			Long tenantId, boolean lock) {
		return jdbcTemplate.queryForList(
				"SELECT * FROM " + TableSchemaService.quote(module.sourceTable())
						+ " WHERE line_id = ? AND tenant_id = ?" + KEY_FILTER
						+ " ORDER BY " + TableSchemaService.quote(source.idColumn()) + (lock ? " FOR UPDATE" : ""),
				line.lineId(), tenantId, key.drawingKey(), key.markKey());
	}

	private List<Column> bomColumns(ModuleSetup module, String kind, Long tenantId) {
		return setup.columns(module.code(), kind, tenantId, "ROW", "PROD_BOM");
	}

	private Map<String, Object> context(Line line, ModuleSetup module, Long tenantId) {
		Map<String, Object> context = new LinkedHashMap<>();
		context.put("lineId", line.lineId());
		context.put("orderId", line.orderId());
		context.put("workOrder", line.workOrder());
		context.put("lineNumber", line.lineNumber());
		context.put("serviceCode", line.serviceCode());
		context.put("serviceDescription", line.service());
		context.put("label", line.label(module.name()));
		context.put("uom", line.uom());
		context.put("uomKind", setup.uomKind(line.uom(), tenantId));
		context.put("dataModule", module.code());
		context.put("moduleName", module.name());
		context.put("productionType", module.fabrication() ? ProductionSetup.FABRICATION : ProductionSetup.STAGE);
		context.put("statusLabel", module.statusLabel());
		Map<String, Object> target = null;
		if (line.targetLineId() != null) {
			Line targetLine = findLine(line.targetLineId(), tenantId);
			if (targetLine != null) {
				ModuleSetup targetModule = setup.module(targetLine.dataModule(), tenantId);
				target = new LinkedHashMap<>();
				target.put("lineId", targetLine.lineId());
				target.put("label", targetLine.label(targetModule == null ? targetLine.dataModule() : targetModule.name()));
				target.put("dataModule", ProductionSetup.upper(targetLine.dataModule()));
				target.put("allowed", setup.flowAllowed(line.dataModule(), targetLine.dataModule(), tenantId));
			}
		}
		context.put("moveTo", target);
		if (module.fabrication()) {
			context.put("stages", stageMaps(setup.stages(module.code(), tenantId)));
		}
		return context;
	}

	private void log(String action, Line line, ModuleSetup module, String table, Long recordId, MarkKey key,
			String ra, BigDecimal qty, String details, Long tenantId, Long userId) {
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("line_id", line.lineId());
		row.put("order_id", line.orderId());
		row.put("data_module", module.code());
		row.put("action", action);
		row.put("table_name", table);
		row.put("record_id", recordId);
		row.put("building_name", key.building());
		row.put("drawing_no", key.drawingKey());
		row.put("mark_no", key.markKey());
		row.put("ra_no", ra);
		row.put("qty", qty == null ? null : round(qty));
		row.put("details", details);
		store.insert(store.schema(CHANGE_LOG), row, tenantId, userId);
	}

	private static String describe(Map<String, Object> row, List<Column> columns) {
		List<String> parts = new ArrayList<>();
		parts.add("Mark " + text(row.get("mark_no")));
		for (Column column : columns) {
			Object value = row.get(ProductionFormulas.snake(column.field()));
			if (value != null && !String.valueOf(value).isBlank()) {
				parts.add(column.label() + " " + ProductionFormulas.display(value));
			}
		}
		return String.join(", ", parts);
	}

	private List<String> configuredModules(Long tenantId) {
		return setup.modules(tenantId).values().stream().filter(ModuleSetup::configured).map(ModuleSetup::code).toList();
	}

	private ModuleSetup configuredModule(Line line, Long tenantId) {
		ModuleSetup module = setup.module(line.dataModule(), tenantId);
		if (module == null || !module.configured()) {
			String name = module == null ? text(line.dataModule()) : module.name();
			throw new InvalidRequestException("Production is not set up for "
					+ (StringUtils.hasText(name) ? name : "this service") + ". Set it in Core Lookup type DATA_MODULE.");
		}
		return module;
	}

	private ModuleSetup fabricationModule(Line line, Long tenantId) {
		ModuleSetup module = configuredModule(line, tenantId);
		if (!module.fabrication()) {
			throw new InvalidRequestException(line.label(module.name()) + " is not a fabrication service.");
		}
		return module;
	}

	private ModuleSetup stageModule(Line line, Long tenantId) {
		ModuleSetup module = configuredModule(line, tenantId);
		if (!module.stage()) {
			throw new InvalidRequestException(line.label(module.name()) + " uses the fabrication screen.");
		}
		return module;
	}

	private Line line(Long lineId, Long tenantId) {
		if (lineId == null) {
			throw new InvalidRequestException("Please select a Service Description.");
		}
		Line line = findLine(lineId, tenantId);
		if (line == null) {
			throw new ResourceNotFoundException("Order line not found.");
		}
		return line;
	}

	private Line findLine(Long lineId, Long tenantId) {
		List<Map<String, Object>> rows = jdbcTemplate.queryForList(LINE_SQL + " AND l.line_id = ?", tenantId, lineId);
		return rows.isEmpty() ? null : toLine(rows.get(0));
	}

	private List<Line> orderLines(Long orderId, Long tenantId) {
		return jdbcTemplate.queryForList(
						LINE_SQL + " AND l.order_id = ? ORDER BY l.line_number NULLS LAST, l.line_id", tenantId, orderId)
				.stream().map(ProductionServiceImpl::toLine).toList();
	}

	private static Line toLine(Map<String, Object> row) {
		Object number = row.get("line_number");
		String lineNumber = number instanceof BigDecimal decimal
				? decimal.stripTrailingZeros().toPlainString()
				: text(number);
		return new Line(
				asLong(row.get("line_id")),
				asLong(row.get("order_id")),
				lineNumber,
				text(row.get("line_type")),
				text(row.get("line_type_desc")),
				text(row.get("uom")),
				text(row.get("data_module")),
				asLong(row.get("target_line_id")),
				text(row.get("order_number")));
	}

	private static List<Map<String, Object>> columnMaps(List<Column> columns) {
		return columns.stream().map(Column::toMap).toList();
	}

	private static List<Map<String, Object>> stageMaps(List<Stage> stages) {
		List<Map<String, Object>> list = new ArrayList<>();
		for (Stage stage : stages) {
			list.add(Map.of("code", stage.code(), "label", stage.label()));
		}
		return list;
	}

	private static Map<String, Object> page(List<Map<String, Object>> rows, Integer page, Integer size) {
		int current = page == null || page < 1 ? 1 : page;
		int perPage = size == null || size < 1 ? Math.max(rows.size(), 1) : size;
		int from = Math.min((current - 1) * perPage, rows.size());
		int to = Math.min(from + perPage, rows.size());
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("data", rows.subList(from, to));
		result.put("page", current);
		result.put("size", perPage);
		result.put("totalElements", rows.size());
		result.put("totalPages", Math.max(1, (int) Math.ceil(rows.size() / (double) perPage)));
		return result;
	}

	private String requireRa(Object raNo) {
		String ra = requireText(raNo, "RA No");
		if (ra.length() > 50) {
			throw new InvalidRequestException("RA No can be at most 50 characters.");
		}
		return ra;
	}

	private static String requireText(Object value, String label) {
		String text = text(value);
		if (!StringUtils.hasText(text)) {
			throw new InvalidRequestException("Please enter " + label + ".");
		}
		return text.trim();
	}

	private static BigDecimal parseNumber(Object value, String label) {
		try {
			return new BigDecimal(String.valueOf(value).trim());
		} catch (NumberFormatException ex) {
			throw new InvalidRequestException("Please enter a valid " + label + ".");
		}
	}

	private static String dataType(TableSchema schema, String column) {
		return schema.column(column) == null ? null : schema.column(column).dataType();
	}

	private static String text(Object value) {
		return value == null ? null : String.valueOf(value).trim();
	}

	private static Long asLong(Object value) {
		if (value == null || String.valueOf(value).isBlank()) {
			return null;
		}
		if (value instanceof Number number) {
			return number.longValue();
		}
		try {
			return new BigDecimal(String.valueOf(value).trim()).longValueExact();
		} catch (NumberFormatException | ArithmeticException ex) {
			throw new InvalidRequestException("Please select a valid record.");
		}
	}

	private static boolean truthy(Object value) {
		if (value instanceof Boolean bool) {
			return bool;
		}
		String text = value == null ? "" : String.valueOf(value).trim();
		return "Y".equalsIgnoreCase(text) || "true".equalsIgnoreCase(text) || "1".equals(text);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> asMap(Object value) {
		return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> asMaps(Object value) {
		List<Map<String, Object>> list = new ArrayList<>();
		if (value instanceof List<?> items) {
			for (Object item : items) {
				if (item instanceof Map<?, ?> map) {
					list.add((Map<String, Object>) map);
				}
			}
		}
		return list;
	}

	private Long tenant() {
		return roleAccessService.resolveTenantIdForCurrentUser();
	}

	private Long user() {
		return currentUserService.requireCurrentUserId();
	}

	private static String placeholders(int count) {
		return String.join(", ", java.util.Collections.nCopies(count, "?"));
	}
}
