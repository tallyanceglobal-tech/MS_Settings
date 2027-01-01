package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.impl.ProductionSetup.ModuleSetup;
import com.deviris.mssettings.service.impl.TableSchemaService.TableSchema;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ReportSupport {

	static final BigDecimal THOUSAND = new BigDecimal("1000");
	static final BigDecimal HUNDRED = new BigDecimal("100");
	private static final Pattern RA_NUMBER = Pattern.compile("(\\d+)\\s*$");
	private static final Pattern NATURAL = Pattern.compile("(\\d+)|(\\D+)");

	private final JdbcTemplate jdbcTemplate;
	private final ProductionSetup setup;
	private final ProductionStore store;
	private final RoleAccessService roleAccessService;
	private final ProductionCache cache;

	public ReportSupport(
			JdbcTemplate jdbcTemplate,
			ProductionSetup setup,
			ProductionStore store,
			RoleAccessService roleAccessService,
			ProductionCache cache) {
		this.jdbcTemplate = jdbcTemplate;
		this.setup = setup;
		this.store = store;
		this.roleAccessService = roleAccessService;
		this.cache = cache;
	}

	public record Header(Long orderId, String orderNumber, String workOrderName, String department, String client,
			BigDecimal visibleScrap, BigDecimal invisibleScrap) {

		public String label() {
			return StringUtils.hasText(workOrderName) ? orderNumber + " · " + workOrderName : orderNumber;
		}
	}

	public record Line(Long lineId, Long orderId, String lineNumber, String serviceCode, String serviceDesc, String uom,
			BigDecimal qty, String dataModule) {

		public String label() {
			String desc = StringUtils.hasText(serviceDesc) ? serviceDesc : StringUtils.hasText(serviceCode) ? serviceCode : uom;
			if (!StringUtils.hasText(desc)) {
				return StringUtils.hasText(lineNumber) ? lineNumber : String.valueOf(lineId);
			}
			return StringUtils.hasText(lineNumber) ? lineNumber + " · " + desc : desc;
		}
	}

	JdbcTemplate jdbc() {
		return jdbcTemplate;
	}

	ProductionSetup setup() {
		return setup;
	}

	Long tenant() {
		return roleAccessService.resolveTenantIdForCurrentUser();
	}

	boolean hasCustomers() {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT to_regclass('cust_accounts') IS NOT NULL", Boolean.class));
	}

	boolean tableExists(String table) {
		if (!StringUtils.hasText(table)) {
			return false;
		}
		TableSchemaService.requireIdentifier(table, "table");
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT to_regclass(?) IS NOT NULL", Boolean.class, table));
	}

	TableSchema schema(String table) {
		return store.schema(table);
	}

	boolean usable(String table, String... columns) {
		if (!tableExists(table)) {
			return false;
		}
		TableSchema schema = schema(table);
		for (String column : columns) {
			if (!schema.hasColumn(column)) {
				return false;
			}
		}
		return true;
	}

	Map<String, ModuleSetup> modules(Long tenantId) {
		return setup.modules(tenantId);
	}

	ModuleSetup fabricationModule(Long tenantId) {
		return modules(tenantId).values().stream().filter(ModuleSetup::fabrication).findFirst().orElse(null);
	}

	List<ModuleSetup> stageModules(Long tenantId) {
		return modules(tenantId).values().stream().filter(ModuleSetup::stage).toList();
	}

	ModuleSetup moduleOf(Line line, Long tenantId) {
		ModuleSetup module = setup.module(line.dataModule(), tenantId);
		return module != null && module.configured() ? module : null;
	}

	List<Long> ids(Collection<Long> raw) {
		List<Long> ids = new ArrayList<>(new LinkedHashSet<>(raw == null ? List.<Long>of() : raw));
		ids.removeIf(id -> id == null);
		return ids;
	}

	List<String> texts(String[] raw) {
		Set<String> out = new LinkedHashSet<>();
		if (raw != null) {
			for (String value : raw) {
				if (value != null && !value.isBlank()) {
					out.add(value.trim());
				}
			}
		}
		return new ArrayList<>(out);
	}

	Map<Long, Header> headers(Long tenantId, List<Long> orderIds) {
		Map<Long, Header> headers = new LinkedHashMap<>();
		if (orderIds.isEmpty()) {
			return headers;
		}
		List<Object> args = new ArrayList<>(List.of(tenantId));
		args.addAll(orderIds);
		String client = hasCustomers() ? "c.account_name" : "NULL";
		String join = hasCustomers() ? " LEFT JOIN cust_accounts c ON c.cust_account_id = h.bill_to_customer_id" : "";
		List<Map<String, Object>> rows = jdbcTemplate.queryForList(
				"SELECT h.order_id, h.order_number, h.work_order_name, h.department, " + client + " AS client,"
						+ " h.scrap_allowance_visible_percent, h.scrap_allowance_invisible_percent"
						+ " FROM order_header_all h" + join
						+ " WHERE h.tenant_id = ? AND h.order_id IN (" + placeholders(orderIds.size()) + ")",
				args.toArray());
		Map<Long, Header> found = new LinkedHashMap<>();
		for (Map<String, Object> row : rows) {
			Long id = asLong(row.get("order_id"));
			found.put(id, new Header(id, text(row.get("order_number")), text(row.get("work_order_name")),
					text(row.get("department")), text(row.get("client")),
					percent(row.get("scrap_allowance_visible_percent")),
					percent(row.get("scrap_allowance_invisible_percent"))));
		}
		for (Long id : orderIds) {
			if (found.containsKey(id)) {
				headers.put(id, found.get(id));
			}
		}
		return headers;
	}

	Map<Long, Header> requireHeaders(Long tenantId, List<Long> orderIds) {
		if (orderIds.isEmpty()) {
			throw new InvalidRequestException("Select at least one work order.");
		}
		Map<Long, Header> headers = headers(tenantId, orderIds);
		if (headers.isEmpty()) {
			throw new InvalidRequestException("The selected work orders were not found.");
		}
		return headers;
	}

	List<Line> lines(Long tenantId, Collection<Long> orderIds) {
		if (orderIds.isEmpty()) {
			return List.of();
		}
		List<Object> args = new ArrayList<>(List.of(tenantId));
		args.addAll(orderIds);
		List<Line> lines = new ArrayList<>();
		for (Map<String, Object> row : jdbcTemplate.queryForList(
				"SELECT line_id, order_id, line_number, line_type, line_type_desc, uom, qty, data_module FROM order_lines_all"
						+ " WHERE tenant_id = ? AND order_id IN (" + placeholders(orderIds.size()) + ") ORDER BY order_id, line_number, line_id",
				args.toArray())) {
			lines.add(new Line(asLong(row.get("line_id")), asLong(row.get("order_id")), plain(row.get("line_number")),
					text(row.get("line_type")), text(row.get("line_type_desc")), text(row.get("uom")),
					ProductionFormulas.num(row.get("qty")), text(row.get("data_module"))));
		}
		return lines;
	}

	List<Line> selectedLines(Long tenantId, Collection<Long> orderIds, Collection<Long> lineIds) {
		Set<Long> wanted = new LinkedHashSet<>(ids(lineIds));
		List<Line> all = lines(tenantId, orderIds);
		if (wanted.isEmpty()) {
			return all;
		}
		return all.stream().filter(line -> wanted.contains(line.lineId())).toList();
	}

	List<Line> moduleOrdered(List<Line> lines, Long tenantId) {
		Map<String, ModuleSetup> modules = modules(tenantId);
		List<Line> sorted = new ArrayList<>(lines);
		sorted.sort(Comparator.comparingInt(line -> {
			ModuleSetup module = modules.get(ProductionSetup.upper(line.dataModule()));
			return module == null || !module.configured() ? 2 : module.fabrication() ? 0 : 1;
		}));
		return sorted;
	}

	Map<String, Object> report(Long tenantId, String name, String request, Collection<Long> orderIds,
			Collection<String> tables, Supplier<Map<String, Object>> loader) {
		String stamp = stamp(tenantId, orderIds, tables);
		return cache.report(tenantId, name, request + "|" + stamp, loader);
	}

	String stamp(Long tenantId, Collection<Long> orderIds, Collection<String> tables) {
		List<String> parts = new ArrayList<>();
		List<Object> args = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>(tables);
		seen.add("order_header_all");
		seen.add("order_lines_all");
		for (String table : seen) {
			if (!StringUtils.hasText(table) || !tableExists(table)) {
				continue;
			}
			TableSchema schema = schema(table);
			if (!schema.hasColumn("tenant_id")) {
				continue;
			}
			String changed = schema.hasColumn("last_update_date") ? "last_update_date"
					: schema.hasColumn("creation_date") ? "creation_date" : null;
			String sql = "SELECT '" + table + "' AS t, COUNT(*) AS n, "
					+ (changed == null ? "NULL" : "MAX(" + TableSchemaService.quote(changed) + ")::text") + " AS m FROM "
					+ TableSchemaService.quote(table) + " WHERE tenant_id = ?";
			args.add(tenantId);
			if (schema.hasColumn("order_id") && !orderIds.isEmpty()) {
				sql += " AND order_id IN (" + placeholders(orderIds.size()) + ")";
				args.addAll(orderIds);
			}
			parts.add(sql);
		}
		if (parts.isEmpty()) {
			return "";
		}
		StringBuilder out = new StringBuilder();
		for (Map<String, Object> row : jdbcTemplate.queryForList(String.join(" UNION ALL ", parts), args.toArray())) {
			out.append(row.get("t")).append(':').append(row.get("n")).append(':').append(row.get("m")).append(';');
		}
		return out.toString();
	}

	List<String> productionTables(Long tenantId) {
		List<String> tables = new ArrayList<>();
		for (ModuleSetup module : modules(tenantId).values()) {
			if (!module.configured()) {
				continue;
			}
			tables.add(module.sourceTable());
			tables.add(module.productionTable());
			if (module.fabrication()) {
				tables.add(module.qtyLogTable());
			}
		}
		return tables;
	}

	Map<String, Object> catalogRow(Map<String, Object> row) {
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("code", ProductionSetup.upper(row.get("lookup_code")));
		out.put("title", text(row.get("meaning")));
		out.put("description", text(row.get("description")));
		out.put("icon", text(row.get("attribute1")));
		out.put("color", text(row.get("attribute2")));
		out.put("seq", seq(row.get("attribute3")));
		return out;
	}

	List<Map<String, Object>> lookup(String type, Long tenantId) {
		List<Map<String, Object>> rows = jdbcTemplate.queryForList(
				"""
				SELECT lookup_code, meaning, description, attribute1, attribute2, attribute3, attribute4, attribute5, attribute6, attribute7, attribute8, tenant_id
				FROM core_lookup_values
				WHERE lookup_type = ?
				  AND lookup_code <> '__TYPE__'
				  AND UPPER(COALESCE(enabled_flag, 'Y')) <> 'N'
				  AND (tenant_id = ? OR tenant_id IS NULL)
				  AND (start_date_active IS NULL OR start_date_active <= CURRENT_DATE)
				  AND (end_date_active IS NULL OR end_date_active >= CURRENT_DATE)
				ORDER BY tenant_id NULLS FIRST, id
				""",
				type, tenantId);
		Map<String, Map<String, Object>> byCode = new LinkedHashMap<>();
		for (Map<String, Object> row : rows) {
			byCode.put(ProductionSetup.upper(row.get("lookup_code")), row);
		}
		List<Map<String, Object>> out = new ArrayList<>(byCode.values());
		out.sort((a, b) -> Integer.compare(seq(a.get("attribute3")), seq(b.get("attribute3"))));
		return out;
	}

	List<Map<String, Object>> sectionMaster(Long tenantId) {
		ModuleSetup fab = fabricationModule(tenantId);
		if (fab == null || !StringUtils.hasText(fab.sectionMasterTable()) || !usable(fab.sectionMasterTable(), "code", "name", "wgt")) {
			return List.of();
		}
		String table = fab.sectionMasterTable();
		return cache.sections(tenantId, table, () -> {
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
		});
	}

	Map<String, Object> lookupRow(String type, String code, Long tenantId) {
		for (Map<String, Object> row : lookup(type, tenantId)) {
			if (ProductionSetup.upper(row.get("lookup_code")).equals(ProductionSetup.upper(code))) {
				return row;
			}
		}
		return Map.of();
	}

	static List<String> words(Object raw) {
		List<String> out = new ArrayList<>();
		for (String part : text(raw).split(",")) {
			if (!part.isBlank()) {
				out.add(part.trim().toLowerCase(Locale.ROOT));
			}
		}
		return out;
	}

	static Map<String, Object> option(Object value, Object label) {
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("value", value);
		out.put("label", label);
		return out;
	}

	static Map<String, Object> page(List<Map<String, Object>> rows, Integer page, Integer size) {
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

	static List<Map<String, Object>> filterSearch(List<Map<String, Object>> rows, String search) {
		if (!StringUtils.hasText(search)) {
			return rows;
		}
		String needle = search.trim().toLowerCase(Locale.ROOT);
		return rows.stream()
				.filter(row -> String.valueOf(row.get("label")).toLowerCase(Locale.ROOT).contains(needle))
				.toList();
	}

	static int compareRa(String left, String right) {
		Long a = raNumber(left);
		Long b = raNumber(right);
		if (a != null && b != null && !a.equals(b)) {
			return Long.compare(a, b);
		}
		if (a != null && b == null) {
			return -1;
		}
		if (a == null && b != null) {
			return 1;
		}
		return String.valueOf(left).compareToIgnoreCase(String.valueOf(right));
	}

	static Long raNumber(String ra) {
		Matcher matcher = RA_NUMBER.matcher(ra == null ? "" : ra);
		if (!matcher.find()) {
			return null;
		}
		try {
			return Long.parseLong(matcher.group(1));
		} catch (NumberFormatException ex) {
			return null;
		}
	}

	static String raList(Collection<String> ras) {
		List<String> sorted = new ArrayList<>(new LinkedHashSet<>(ras));
		sorted.removeIf(ra -> !StringUtils.hasText(ra));
		sorted.sort(ReportSupport::compareRa);
		return String.join(", ", sorted);
	}

	static int compareNatural(String left, String right) {
		Matcher a = NATURAL.matcher(left == null ? "" : left.toLowerCase(Locale.ROOT));
		Matcher b = NATURAL.matcher(right == null ? "" : right.toLowerCase(Locale.ROOT));
		while (true) {
			boolean hasA = a.find();
			boolean hasB = b.find();
			if (!hasA || !hasB) {
				return Boolean.compare(hasA, hasB);
			}
			String partA = a.group();
			String partB = b.group();
			int result;
			if (a.group(1) != null && b.group(1) != null) {
				result = new BigDecimal(partA).compareTo(new BigDecimal(partB));
			} else {
				result = partA.compareTo(partB);
			}
			if (result != 0) {
				return result;
			}
		}
	}

	static BigDecimal tonnes(BigDecimal kg) {
		return (kg == null ? BigDecimal.ZERO : kg).divide(THOUSAND, 10, RoundingMode.HALF_UP);
	}

	static BigDecimal r3(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(3, RoundingMode.HALF_UP);
	}

	static BigDecimal percent(Object raw) {
		String text = raw == null ? "" : String.valueOf(raw).replace("%", "").trim();
		if (text.isEmpty()) {
			return BigDecimal.ZERO;
		}
		try {
			return new BigDecimal(text);
		} catch (NumberFormatException ex) {
			return BigDecimal.ZERO;
		}
	}

	static String placeholders(int count) {
		return String.join(", ", Collections.nCopies(Math.max(count, 1), "?"));
	}

	static String text(Object value) {
		return value == null ? "" : String.valueOf(value).trim();
	}

	static String plain(Object value) {
		if (value instanceof BigDecimal decimal) {
			return decimal.stripTrailingZeros().toPlainString();
		}
		return text(value);
	}

	static Long asLong(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof Number number) {
			return number.longValue();
		}
		try {
			return Long.parseLong(String.valueOf(value).trim());
		} catch (NumberFormatException ex) {
			return null;
		}
	}

	static int seq(Object value) {
		try {
			return Integer.parseInt(String.valueOf(value).trim());
		} catch (NumberFormatException ex) {
			return Integer.MAX_VALUE;
		}
	}

	static String key(Object drawing, Object mark) {
		return text(drawing) + "\u0001" + text(mark);
	}
}
