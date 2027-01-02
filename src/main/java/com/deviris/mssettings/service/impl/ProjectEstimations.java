package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.CurrentUserService;
import com.deviris.mssettings.service.impl.BillingInvoices.Document;
import com.deviris.mssettings.service.impl.ConfigModule.Field;
import com.deviris.mssettings.service.impl.ConfigModule.Module;
import com.deviris.mssettings.service.impl.ConfigModule.Tab;
import com.deviris.mssettings.service.impl.RtfDocument.Cell;
import com.deviris.mssettings.service.impl.TableSchemaService.TableSchema;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.deviris.mssettings.service.impl.BillingInvoices.amount;
import static com.deviris.mssettings.service.impl.BillingInvoices.num;
import static com.deviris.mssettings.service.impl.ConfigModule.decimal;
import static com.deviris.mssettings.service.impl.ConfigModule.map;
import static com.deviris.mssettings.service.impl.ConfigModule.maps;
import static com.deviris.mssettings.service.impl.ReportSupport.option;
import static com.deviris.mssettings.service.impl.ReportSupport.page;
import static com.deviris.mssettings.service.impl.ReportSupport.text;

@Service
public class ProjectEstimations {

	static final String ENTITY = "PROJECT_ESTIMATION";
	private static final String VIEW = "estimation";
	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private final ConfigModule config;
	private final ReportSupport support;
	private final ProductionStore store;
	private final CurrentUserService currentUser;
	private final BillingInvoices billing;

	public ProjectEstimations(ConfigModule config, ReportSupport support, ProductionStore store,
			CurrentUserService currentUser, BillingInvoices billing) {
		this.config = config;
		this.support = support;
		this.store = store;
		this.currentUser = currentUser;
		this.billing = billing;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> clients(String search) {
		Module module = config.load(ENTITY);
		TableSchema schema = schema(module);
		List<Object> args = new ArrayList<>(List.of(support.tenant()));
		String sql = "SELECT DISTINCT TRIM(client_name) AS v FROM " + TableSchemaService.quote(schema.tableName())
				+ " WHERE tenant_id = ? AND COALESCE(TRIM(client_name), '') <> ''";
		if (StringUtils.hasText(search)) {
			sql += " AND client_name ILIKE ?";
			args.add("%" + search.trim() + "%");
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		for (String value : support.jdbc().queryForList(sql + " ORDER BY 1", String.class, args.toArray())) {
			rows.add(option(value, value));
		}
		return page(rows, 1, null);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> projects(String clientName, String search) {
		Module module = config.load(ENTITY);
		TableSchema schema = schema(module);
		List<Object> args = new ArrayList<>(List.of(support.tenant()));
		String sql = "SELECT DISTINCT TRIM(project_name) AS v FROM " + TableSchemaService.quote(schema.tableName())
				+ " WHERE tenant_id = ? AND COALESCE(TRIM(project_name), '') <> ''";
		if (StringUtils.hasText(clientName)) {
			sql += " AND LOWER(TRIM(client_name)) = LOWER(TRIM(?))";
			args.add(clientName);
		}
		if (StringUtils.hasText(search)) {
			sql += " AND project_name ILIKE ?";
			args.add("%" + search.trim() + "%");
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		for (String value : support.jdbc().queryForList(sql + " ORDER BY 1", String.class, args.toArray())) {
			rows.add(option(value, value));
		}
		return page(rows, 1, null);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> estimation(String clientName, String projectName) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(VIEW);
		if (!StringUtils.hasText(clientName) || !StringUtils.hasText(projectName)) {
			throw new InvalidRequestException(module.message("selectFilters", "Please select Client Name and Project Name."));
		}
		TableSchema schema = schema(module);
		List<Map<String, Object>> stored = support.jdbc().queryForList(
				"SELECT * FROM " + TableSchemaService.quote(schema.tableName())
						+ " WHERE tenant_id = ? AND LOWER(TRIM(client_name)) = LOWER(TRIM(?)) AND LOWER(TRIM(project_name)) = LOWER(TRIM(?))"
						+ " ORDER BY ser_no NULLS LAST, " + TableSchemaService.quote(schema.idColumn()),
				support.tenant(), clientName, projectName);
		if (stored.isEmpty()) {
			throw new InvalidRequestException(module.message("notFound", "No estimation found for the selected Client and Project."));
		}
		Map<String, Object> first = stored.get(0);
		Map<String, Object> header = new LinkedHashMap<>();
		List<Field> headerFields = new ArrayList<>(header(tab));
		headerFields.addAll(tab.at("TOTAL"));
		for (Field field : headerFields) {
			if (field.column() != null && first.containsKey(field.column())) {
				header.put(field.javaName(), output(first.get(field.column())));
			}
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : stored) {
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("id", row.get(schema.idColumn()));
			for (Field field : tab.at("COLUMN")) {
				if (field.column() != null) {
					out.put(field.javaName(), output(row.get(field.column())));
				}
			}
			rows.add(out);
		}
		Map<String, Object> result = calculate(module, tab, header, rows);
		result.put("header", header);
		return result;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> preview(Map<String, Object> body) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(VIEW);
		Map<String, Object> request = body == null ? Map.of() : body;
		return calculate(module, tab, map(request.get("header")), maps(request.get("rows")));
	}

	@Transactional
	public Map<String, Object> save(Map<String, Object> body) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(VIEW);
		TableSchema schema = schema(module);
		Map<String, Object> request = body == null ? Map.of() : body;
		Map<String, Object> rawHeader = map(request.get("header"));
		Map<String, Object> header = new LinkedHashMap<>();
		for (Field field : header(tab)) {
			header.put(field.javaName(), config.check(field, rawHeader.get(field.javaName()), ""));
		}
		for (Field field : tab.at("TOTAL")) {
			Object value = config.check(field, rawHeader.get(field.javaName()), "");
			header.put(field.javaName(), value);
		}
		String client = text(header.get("clientName"));
		String project = text(header.get("projectName"));
		if (!StringUtils.hasText(client) || !StringUtils.hasText(project)) {
			throw new InvalidRequestException(module.message("required", "Client and Project Name are required."));
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		List<Map<String, Object>> rawRows = maps(request.get("rows"));
		for (int i = 0; i < rawRows.size(); i++) {
			Map<String, Object> raw = rawRows.get(i);
			if (blank(tab, raw)) {
				continue;
			}
			Map<String, Object> clean = new LinkedHashMap<>();
			for (Field field : tab.at("COLUMN")) {
				if (isDisabled(field)) {
					continue;
				}
				clean.put(field.javaName(), config.check(field, raw.get(field.javaName()), "Row " + (i + 1) + ": "));
			}
			rows.add(clean);
		}
		if (rows.isEmpty()) {
			throw new InvalidRequestException(module.message("noRows", "Please add at least one estimation row."));
		}
		Map<String, Object> calc = calculate(module, tab, header, rows);
		Map<String, Object> totals = map(calc.get("totals"));
		List<Map<String, Object>> computed = maps(calc.get("rows"));
		Long tenantId = support.tenant();
		String originalClient = text(request.get("originalClientName"));
		String originalProject = text(request.get("originalProjectName"));
		if (!StringUtils.hasText(originalClient) || !StringUtils.hasText(originalProject)) {
			Integer exists = support.jdbc().queryForObject("SELECT COUNT(*) FROM " + TableSchemaService.quote(schema.tableName())
					+ " WHERE tenant_id = ? AND LOWER(TRIM(client_name)) = LOWER(TRIM(?)) AND LOWER(TRIM(project_name)) = LOWER(TRIM(?))",
					Integer.class, tenantId, client, project);
			if (exists != null && exists > 0) {
				throw new InvalidRequestException(module.message("duplicate",
						"An estimation already exists for this Client and Project. Search it to update."));
			}
		} else {
			support.jdbc().update("DELETE FROM " + TableSchemaService.quote(schema.tableName())
					+ " WHERE tenant_id = ? AND LOWER(TRIM(client_name)) = LOWER(TRIM(?)) AND LOWER(TRIM(project_name)) = LOWER(TRIM(?))",
					tenantId, originalClient, originalProject);
		}
		Long userId = currentUser.requireCurrentUserId();
		int serial = 1;
		for (Map<String, Object> row : computed) {
			Map<String, Object> values = new LinkedHashMap<>();
			for (Field field : header(tab)) {
				if (field.column() != null) {
					values.put(field.column(), header.get(field.javaName()));
				}
			}
			for (Field field : tab.at("TOTAL")) {
				if (field.column() != null) {
					values.put(field.column(), header.get(field.javaName()));
				}
			}
			for (Field field : tab.at("COLUMN")) {
				if (field.column() != null) {
					values.put(field.column(), row.get(field.javaName()));
				}
			}
			values.put("ser_no", serial++);
			values.put("sub_total", totals.get("subtotal"));
			values.put("gst", totals.get("gst"));
			values.put("total_amount_after_gst", totals.get("totalAfterGst"));
			values.put("statutory_expenses", totals.get("statutory"));
			values.put("profit", totals.get("profit"));
			BigDecimal misc = num(totals.get("misc"));
			values.put("miscellenious", misc.signum() > 0 ? module.label("miscText", "Miscellaneous") + ": " + misc.toPlainString() : "");
			values.put("misc_amount", misc);
			values.put("grand_total", totals.get("grandTotal"));
			store.insert(schema, values, tenantId, userId);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("saved", computed.size());
		result.put("message", StringUtils.hasText(originalClient) ? module.message("updated", "Estimation updated successfully!")
				: module.message("saved", "Estimation saved successfully!"));
		return result;
	}

	@Transactional
	public Map<String, Object> delete(String clientName, String projectName) {
		Module module = config.load(ENTITY);
		TableSchema schema = schema(module);
		int removed = support.jdbc().update("DELETE FROM " + TableSchemaService.quote(schema.tableName())
				+ " WHERE tenant_id = ? AND LOWER(TRIM(client_name)) = LOWER(TRIM(?)) AND LOWER(TRIM(project_name)) = LOWER(TRIM(?))",
				support.tenant(), clientName, projectName);
		if (removed == 0) {
			throw new InvalidRequestException(module.message("notFound", "No estimation found for the selected Client and Project."));
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("deleted", removed);
		result.put("message", module.message("deleted", "Estimation deleted."));
		return result;
	}

	@Transactional(readOnly = true)
	public Document rtf(String clientName, String projectName) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(VIEW);
		Map<String, Object> data = estimation(clientName, projectName);
		Map<String, Object> header = map(data.get("header"));
		Map<String, Object> totals = map(data.get("totals"));
		Map<String, Object> provider = providerOf();
		RtfDocument doc = new RtfDocument();
		int w = doc.width();
		if (StringUtils.hasText(text(provider.get("companyName")))) {
			doc.coloredHeading(text(provider.get("companyName")).toUpperCase(Locale.ROOT), 30, 'c');
			doc.paragraph(text(provider.get("address")), 'c', false, 18);
			List<String> contact = new ArrayList<>();
			for (String key : List.of("email", "contactNumber")) {
				if (StringUtils.hasText(text(provider.get(key)))) {
					contact.add(text(provider.get(key)));
				}
			}
			doc.muted(String.join("  |  ", contact), 'c');
		}
		doc.heading(tab.label("title", "ESTIMATION QUOTATION"), 28, 'c');
		List<String> meta = new ArrayList<>();
		for (Field field : header(tab)) {
			if (Boolean.TRUE.equals(field.attrs().get("print")) || field.attrs().get("print") == null) {
				String value = text(header.get(field.javaName()));
				meta.add(field.prompt() + ": " + (StringUtils.hasText(value) ? value : "-"));
			}
		}
		doc.paragraph(String.join("   |   ", meta), 'c', false, 20);
		doc.space();
		List<Field> columns = tab.at("COLUMN");
		int[] parts = new int[columns.size() + 1];
		parts[0] = 6;
		for (int i = 0; i < columns.size(); i++) {
			BigDecimal width = decimal(columns.get(i).attrs().get("width"));
			parts[i + 1] = width == null ? 12 : width.intValue();
		}
		int[] widths = RtfDocument.split(w, parts);
		List<String> head = new ArrayList<>(List.of(tab.label("sNo", "S.No")));
		columns.forEach(c -> head.add(c.prompt()));
		char[] aligns = new char[columns.size() + 1];
		aligns[0] = 'c';
		for (int i = 0; i < columns.size(); i++) {
			aligns[i + 1] = columns.get(i).isNumber() ? 'r' : 'l';
		}
		List<List<String>> body = new ArrayList<>();
		int n = 1;
		for (Map<String, Object> row : maps(data.get("rows"))) {
			List<String> cells = new ArrayList<>(List.of(String.valueOf(n++)));
			for (Field column : columns) {
				Object value = row.get(column.javaName());
				cells.add(column.isNumber() ? ("qty".equalsIgnoreCase(column.attr("format")) ? num(value).stripTrailingZeros().toPlainString() : amount(value)) : text(value));
			}
			body.add(cells);
		}
		doc.table(widths, head, body, aligns);
		int[] sum = RtfDocument.split(w, 7, 3);
		for (Map<String, Object> line : maps(data.get("summary"))) {
			boolean strong = Boolean.TRUE.equals(line.get("strong"));
			doc.row(List.of(Cell.of(text(line.get("label")), sum[0]).right().bold().shade(strong ? RtfDocument.SHADE_DARK : RtfDocument.SHADE_LIGHT),
					Cell.of(amount(line.get("value")), sum[1]).right().bold().shade(strong ? RtfDocument.SHADE_DARK : RtfDocument.SHADE_LIGHT)));
		}
		String name = ("Estimation_" + text(header.get("clientName")) + "_" + text(header.get("projectName")))
				.replaceAll("[^A-Za-z0-9._-]+", "_") + ".rtf";
		return new Document(name, doc.bytes());
	}

	private Map<String, Object> providerOf() {
		try {
			Module billingModule = config.load(BillingInvoices.ENTITY);
			return billing.providerFor(billingModule, support.tenant());
		} catch (InvalidRequestException ex) {
			return Map.of();
		}
	}

	private Map<String, Object> calculate(Module module, Tab tab, Map<String, Object> header, List<Map<String, Object>> rows) {
		List<Map<String, Object>> out = new ArrayList<>();
		BigDecimal subtotal = BigDecimal.ZERO;
		String qtyName = role(tab, "qty", "qty");
		String priceName = role(tab, "price", "price");
		String amountName = role(tab, "amount", "totalAmount");
		for (Map<String, Object> row : rows) {
			Map<String, Object> item = new LinkedHashMap<>(row);
			BigDecimal qty = num(row.get(qtyName));
			BigDecimal price = num(row.get(priceName));
			BigDecimal line = qty.multiply(price).setScale(2, RoundingMode.HALF_UP);
			item.put(amountName, line);
			out.add(item);
			subtotal = subtotal.add(line);
		}
		BigDecimal gstRate = totalValue(tab, header, "gstRate");
		BigDecimal statutory = totalValue(tab, header, "statutory");
		BigDecimal profitRate = totalValue(tab, header, "profitPercent");
		BigDecimal misc = totalValue(tab, header, "misc");
		BigDecimal gst = subtotal.multiply(gstRate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
		BigDecimal profit = subtotal.multiply(profitRate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
		BigDecimal grand = subtotal.add(gst).add(statutory).add(profit).add(misc).setScale(2, RoundingMode.HALF_UP);
		Map<String, Object> totals = new LinkedHashMap<>();
		totals.put("subtotal", subtotal.setScale(2, RoundingMode.HALF_UP));
		totals.put("gstRate", gstRate);
		totals.put("gst", gst);
		totals.put("totalAfterGst", subtotal.add(gst).setScale(2, RoundingMode.HALF_UP));
		totals.put("statutory", statutory.setScale(2, RoundingMode.HALF_UP));
		totals.put("profitPercent", profitRate);
		totals.put("profit", profit);
		totals.put("misc", misc.setScale(2, RoundingMode.HALF_UP));
		totals.put("grandTotal", grand);
		List<Map<String, Object>> summary = new ArrayList<>();
		summary.add(line(tab.label("subtotal", "Subtotal") + " (" + out.size() + " " + tab.label("items", "items") + ")", totals.get("subtotal"), false));
		summary.add(line(tab.label("gst", "GST") + " @ " + gstRate.stripTrailingZeros().toPlainString() + "%", gst, false));
		summary.add(line(tab.label("statutory", "Statutory Expenses (EPF & ESI)"), totals.get("statutory"), false));
		summary.add(line(tab.label("profit", "Profit") + " (" + profitRate.stripTrailingZeros().toPlainString() + "%)", profit, false));
		summary.add(line(tab.label("misc", "Miscellaneous"), totals.get("misc"), false));
		summary.add(line(tab.label("grandTotal", "GRAND TOTAL"), grand, true));
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("rows", out);
		result.put("totals", totals);
		result.put("summary", summary);
		return result;
	}

	private static Map<String, Object> line(String label, Object value, boolean strong) {
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("label", label);
		out.put("value", value);
		out.put("strong", strong);
		return out;
	}

	private BigDecimal totalValue(Tab tab, Map<String, Object> header, String role) {
		for (Field field : tab.at("TOTAL")) {
			if (role.equalsIgnoreCase(field.attr("role"))) {
				BigDecimal value = decimal(header.get(field.javaName()));
				if (value == null) {
					value = decimal(field.attr("defaultValue"));
				}
				return value == null ? BigDecimal.ZERO : value;
			}
		}
		return BigDecimal.ZERO;
	}

	private static String role(Tab tab, String role, String fallback) {
		for (Field field : tab.at("COLUMN")) {
			if (role.equalsIgnoreCase(field.attr("role"))) {
				return field.javaName();
			}
		}
		return fallback;
	}

	private static List<Field> header(Tab tab) {
		return tab.at("HEADER");
	}

	private static boolean isDisabled(Field field) {
		Object disabled = field.attrs().get("disabled");
		return disabled != null && ("Y".equalsIgnoreCase(String.valueOf(disabled)) || Boolean.TRUE.equals(disabled));
	}

	private static boolean blank(Tab tab, Map<String, Object> row) {
		for (Field field : tab.at("COLUMN")) {
			if (isDisabled(field)) {
				continue;
			}
			if (StringUtils.hasText(text(row.get(field.javaName())))) {
				return false;
			}
		}
		return true;
	}

	private static Object output(Object value) {
		if (value instanceof BigDecimal decimal) {
			return decimal.stripTrailingZeros().toPlainString();
		}
		return value;
	}

	private TableSchema schema(Module module) {
		String table = module.table("tableName", "project_estimations_details_all");
		if (!support.tableExists(table)) {
			throw new InvalidRequestException("The table " + table + " is not set up yet.");
		}
		TableSchema schema = support.schema(table);
		for (String column : List.of("tenant_id", "client_name", "project_name")) {
			if (!schema.hasColumn(column)) {
				throw new InvalidRequestException("The table " + table + " needs a " + column + " column.");
			}
		}
		return schema;
	}
}
