package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.ReportService;
import com.deviris.mssettings.service.RoleAccessService;
import com.deviris.mssettings.service.impl.ProductionSetup.ModuleSetup;
import com.deviris.mssettings.service.impl.TableSchemaService.TableSchema;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.deviris.mssettings.service.impl.ProductionFormulas.num;
import static com.deviris.mssettings.service.impl.ProductionFormulas.round;

@Service
public class ReportServiceImpl implements ReportService {

	private static final Pattern RA_NUMBER = Pattern.compile("(\\d+)\\s*$");
	private static final BigDecimal KG_PER_TONNE = new BigDecimal("1000");

	private final JdbcTemplate jdbcTemplate;
	private final ProductionSetup setup;
	private final ProductionStore store;
	private final RoleAccessService roleAccessService;
	private final ProductionCache cache;

	public ReportServiceImpl(
			JdbcTemplate jdbcTemplate,
			ProductionSetup setup,
			ProductionStore store,
			RoleAccessService roleAccessService,
			ProductionCache cache) {
		this.cache = cache;
		this.jdbcTemplate = jdbcTemplate;
		this.setup = setup;
		this.store = store;
		this.roleAccessService = roleAccessService;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> orderStatusClients(String search, Integer page, Integer size) {
		Long tenantId = tenant();
		if (!hasCustomers()) {
			return page(List.of(), page, size);
		}
		List<Object> args = new ArrayList<>(List.of(tenantId));
		StringBuilder sql = new StringBuilder("""
				SELECT h.bill_to_customer_id AS client_id, MAX(c.account_name) AS name, MAX(c.account_number) AS number
				FROM order_header_all h
				LEFT JOIN cust_accounts c ON c.cust_account_id = h.bill_to_customer_id
				WHERE h.tenant_id = ? AND h.bill_to_customer_id IS NOT NULL""");
		if (StringUtils.hasText(search)) {
			sql.append(" AND (c.account_name ILIKE ? OR c.account_number ILIKE ?)");
			String like = "%" + search.trim() + "%";
			args.add(like);
			args.add(like);
		}
		sql.append(" GROUP BY h.bill_to_customer_id ORDER BY MAX(c.account_name), h.bill_to_customer_id");
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
			String name = text(row.get("name"));
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("clientId", row.get("client_id"));
			out.put("label", StringUtils.hasText(name) ? name : text(row.get("client_id")));
			rows.add(out);
		}
		return page(rows, page, size);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> orderStatusWorkOrders(Long clientId, String search, Integer page, Integer size) {
		Long tenantId = tenant();
		List<Object> args = new ArrayList<>(List.of(tenantId));
		StringBuilder sql = new StringBuilder(
				"SELECT order_id, order_number, work_order_name FROM order_header_all WHERE tenant_id = ?");
		if (clientId != null) {
			sql.append(" AND bill_to_customer_id = ?");
			args.add(clientId);
		}
		if (StringUtils.hasText(search)) {
			sql.append(" AND (CAST(order_number AS varchar) ILIKE ? OR work_order_name ILIKE ?)");
			String like = "%" + search.trim() + "%";
			args.add(like);
			args.add(like);
		}
		sql.append(" ORDER BY order_id DESC");
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
			rows.add(workOrder(row));
		}
		return page(rows, page, size);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> orderStatus(Long clientId, List<Long> orderIds, boolean markTotals) {
		Long tenantId = tenant();
		List<Long> ids = new ArrayList<>(new LinkedHashSet<>(orderIds == null ? List.<Long>of() : orderIds));
		ids.removeIf(id -> id == null);
		if (ids.isEmpty()) {
			throw new InvalidRequestException("Select at least one work order.");
		}
		List<Object> stampArgs = new ArrayList<>();
		stampArgs.add(tenantId);
		stampArgs.addAll(ids);
		stampArgs.add(tenantId);
		stampArgs.addAll(ids);
		Map<String, Object> stamp = jdbcTemplate.queryForMap(
				"SELECT (SELECT COUNT(*) || ':' || COALESCE(MAX(last_update_date)::text, '') FROM order_lines_all"
						+ " WHERE tenant_id = ? AND order_id IN (" + placeholders(ids.size()) + ")) AS lines,"
						+ " (SELECT COALESCE(MAX(last_update_date)::text, '') FROM order_header_all"
						+ " WHERE tenant_id = ? AND order_id IN (" + placeholders(ids.size()) + ")) AS headers",
				stampArgs.toArray());
		String request = ids + "|" + clientId + "|" + markTotals + "|" + stamp.get("lines") + "|" + stamp.get("headers");
		return cache.orderStatus(tenantId, request, () -> buildOrderStatus(tenantId, clientId, ids, markTotals));
	}

	private Map<String, Object> buildOrderStatus(Long tenantId, Long clientId, List<Long> ids, boolean markTotals) {
		List<Object> headerArgs = new ArrayList<>(List.of(tenantId));
		headerArgs.addAll(ids);
		String headerSql = hasCustomers()
				? "SELECT h.order_id, h.order_number, h.work_order_name, h.bill_to_customer_id, c.account_name"
						+ " FROM order_header_all h LEFT JOIN cust_accounts c ON c.cust_account_id = h.bill_to_customer_id"
						+ " WHERE h.tenant_id = ? AND h.order_id IN (" + placeholders(ids.size()) + ")"
				: "SELECT h.order_id, h.order_number, h.work_order_name, h.bill_to_customer_id, NULL AS account_name"
						+ " FROM order_header_all h WHERE h.tenant_id = ? AND h.order_id IN (" + placeholders(ids.size()) + ")";
		if (clientId != null) {
			headerSql += " AND h.bill_to_customer_id = ?";
			headerArgs.add(clientId);
		}
		Map<Long, Map<String, Object>> headers = new LinkedHashMap<>();
		for (Map<String, Object> row : jdbcTemplate.queryForList(headerSql, headerArgs.toArray())) {
			headers.put(((Number) row.get("order_id")).longValue(), row);
		}
		List<Long> found = ids.stream().filter(headers::containsKey).toList();
		if (found.isEmpty()) {
			throw new InvalidRequestException("The selected work orders were not found for this client.");
		}

		List<Object> lineArgs = new ArrayList<>(List.of(tenantId));
		lineArgs.addAll(found);
		List<Map<String, Object>> lines = jdbcTemplate.queryForList(
				"SELECT line_id, order_id, line_number, line_type, line_type_desc, uom, qty FROM order_lines_all"
						+ " WHERE tenant_id = ? AND order_id IN (" + placeholders(found.size()) + ") ORDER BY line_id",
				lineArgs.toArray());
		lines = new ArrayList<>(lines);
		lines.sort(Comparator.comparingInt(line -> found.indexOf(((Number) line.get("order_id")).longValue())));

		Map<Long, Map<String, BigDecimal>> done = doneByLine(lines, tenantId, markTotals);
		Set<String> raSet = new LinkedHashSet<>();
		done.values().forEach(map -> raSet.addAll(map.keySet()));
		List<String> raNumbers = new ArrayList<>(raSet);
		raNumbers.sort(ReportServiceImpl::compareRa);

		List<Map<String, Object>> rows = new ArrayList<>();
		BigDecimal qtyTotal = BigDecimal.ZERO;
		BigDecimal completionTotal = BigDecimal.ZERO;
		BigDecimal balanceTotal = BigDecimal.ZERO;
		Map<String, BigDecimal> raTotals = new LinkedHashMap<>();
		raNumbers.forEach(ra -> raTotals.put(ra, BigDecimal.ZERO));
		for (Map<String, Object> line : lines) {
			Long lineId = ((Number) line.get("line_id")).longValue();
			Long orderId = ((Number) line.get("order_id")).longValue();
			Map<String, Object> header = headers.get(orderId);
			BigDecimal divisor = ProductionSetup.WEIGHT.equals(setup.uomKind(text(line.get("uom")), tenantId))
					? KG_PER_TONNE : BigDecimal.ONE;
			BigDecimal qty = num(line.get("qty"));
			Map<String, Object> raValues = new LinkedHashMap<>();
			BigDecimal completion = BigDecimal.ZERO;
			for (Map.Entry<String, BigDecimal> entry : done.getOrDefault(lineId, Map.of()).entrySet()) {
				BigDecimal value = entry.getValue().divide(divisor, 6, RoundingMode.HALF_UP);
				raValues.put(entry.getKey(), round(value));
				completion = completion.add(value);
				raTotals.merge(entry.getKey(), value, BigDecimal::add);
			}
			BigDecimal balance = qty.subtract(completion);
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("orderId", orderId);
			row.put("workOrder", header.get("order_number"));
			row.put("lineId", lineId);
			row.put("serNo", line.get("line_number"));
			row.put("serviceCode", line.get("line_type"));
			row.put("serviceDesc", line.get("line_type_desc"));
			row.put("uom", line.get("uom"));
			row.put("qty", round(qty));
			row.put("raValues", raValues);
			row.put("totalCompletionQty", round(completion));
			row.put("balanceQty", round(balance));
			rows.add(row);
			qtyTotal = qtyTotal.add(qty);
			completionTotal = completionTotal.add(completion);
			balanceTotal = balanceTotal.add(balance);
		}
		Map<String, Object> raTotalOut = new LinkedHashMap<>();
		raTotals.forEach((ra, value) -> raTotalOut.put(ra, round(value)));
		Map<String, Object> totals = new LinkedHashMap<>();
		totals.put("qty", round(qtyTotal));
		totals.put("raValues", raTotalOut);
		totals.put("totalCompletionQty", round(completionTotal));
		totals.put("balanceQty", round(balanceTotal));

		List<Map<String, Object>> workOrders = new ArrayList<>();
		Set<String> clients = new LinkedHashSet<>();
		for (Long id : found) {
			Map<String, Object> header = headers.get(id);
			workOrders.add(workOrder(header));
			String client = text(header.get("account_name"));
			if (StringUtils.hasText(client)) {
				clients.add(client);
			}
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("client", String.join(", ", clients));
		result.put("workOrders", workOrders);
		result.put("raNumbers", raNumbers);
		result.put("rows", rows);
		result.put("totals", totals);
		return result;
	}

	private Map<Long, Map<String, BigDecimal>> doneByLine(List<Map<String, Object>> lines, Long tenantId, boolean markTotals) {
		Map<Long, Map<String, BigDecimal>> done = new LinkedHashMap<>();
		if (lines.isEmpty()) {
			return done;
		}
		List<Long> lineIds = lines.stream().map(line -> ((Number) line.get("line_id")).longValue()).toList();
		Set<String> sources = new LinkedHashSet<>();
		List<String> parts = new ArrayList<>();
		List<Object> args = new ArrayList<>();
		for (ModuleSetup module : setup.modules(tenantId).values()) {
			if (!module.configured()) {
				continue;
			}
			String table = module.fabrication() && markTotals ? module.qtyLogTable() : module.productionTable();
			String column = module.fabrication() ? "total_marked_wgt" : "total_mark_weight";
			if (!sources.add(table + "." + column)) {
				continue;
			}
			TableSchema schema = store.schema(table);
			if (!schema.hasColumn(column) || !schema.hasColumn("ra_no") || !schema.hasColumn("line_id")
					|| !schema.hasColumn("tenant_id")) {
				continue;
			}
			parts.add("SELECT line_id, TRIM(ra_no) AS ra_no, " + TableSchemaService.quote(column) + " AS done FROM "
					+ TableSchemaService.quote(table) + " WHERE tenant_id = ? AND line_id IN ("
					+ placeholders(lineIds.size()) + ")");
			args.add(tenantId);
			args.addAll(lineIds);
		}
		if (parts.isEmpty()) {
			return done;
		}
		String sql = "SELECT line_id, ra_no, SUM(done) AS done FROM (" + String.join(" UNION ALL ", parts)
				+ ") u WHERE COALESCE(ra_no, '') <> '' GROUP BY line_id, ra_no";
		for (Map<String, Object> row : jdbcTemplate.queryForList(sql, args.toArray())) {
			Long lineId = ((Number) row.get("line_id")).longValue();
			done.computeIfAbsent(lineId, key -> new LinkedHashMap<>())
					.merge(text(row.get("ra_no")), num(row.get("done")), BigDecimal::add);
		}
		return done;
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
		return left.compareToIgnoreCase(right);
	}

	private static Long raNumber(String ra) {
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

	private static Map<String, Object> workOrder(Map<String, Object> row) {
		String number = text(row.get("order_number"));
		String name = text(row.get("work_order_name"));
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("orderId", row.get("order_id"));
		out.put("workOrder", number);
		out.put("workOrderName", name);
		out.put("label", StringUtils.hasText(name) ? number + " · " + name : number);
		return out;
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

	private boolean hasCustomers() {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT to_regclass('cust_accounts') IS NOT NULL", Boolean.class));
	}

	private static String placeholders(int count) {
		return String.join(", ", java.util.Collections.nCopies(count, "?"));
	}

	private static String text(Object value) {
		return value == null ? "" : String.valueOf(value).trim();
	}

	private Long tenant() {
		return roleAccessService.resolveTenantIdForCurrentUser();
	}
}
