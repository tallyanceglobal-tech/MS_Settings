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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.deviris.mssettings.service.impl.BillingInvoices.amount;
import static com.deviris.mssettings.service.impl.BillingInvoices.display;
import static com.deviris.mssettings.service.impl.BillingInvoices.num;
import static com.deviris.mssettings.service.impl.ConfigModule.decimal;
import static com.deviris.mssettings.service.impl.ConfigModule.map;
import static com.deviris.mssettings.service.impl.ConfigModule.maps;
import static com.deviris.mssettings.service.impl.ReportSupport.text;

@Service
public class Quotations {

	static final String ENTITY = "QUOTATIONS";

	private final ConfigModule config;
	private final ReportSupport support;
	private final ProductionStore store;
	private final CurrentUserService currentUser;
	private final BillingInvoices billing;

	public Quotations(ConfigModule config, ReportSupport support, ProductionStore store, CurrentUserService currentUser,
			BillingInvoices billing) {
		this.config = config;
		this.support = support;
		this.store = store;
		this.currentUser = currentUser;
		this.billing = billing;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> setup(String view) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(view);
		Long tenantId = support.tenant();
		Map<String, Object> provider = provider(tenantId);
		Map<String, Object> defaults = new LinkedHashMap<>();
		for (Field field : tab.fields()) {
			Object value = defaultOf(field, provider);
			if (value != null) {
				defaults.put(field.javaName(), value);
			}
		}
		List<Map<String, Object>> terms = new ArrayList<>();
		String lookup = tab.attr("termsLookup");
		if (StringUtils.hasText(lookup)) {
			for (Map<String, Object> row : support.lookup(lookup, tenantId)) {
				Map<String, Object> term = new LinkedHashMap<>();
				String meaning = text(row.get("meaning"));
				String description = text(row.get("description"));
				term.put("text", StringUtils.hasText(description) ? description : meaning);
				term.put("checked", !"N".equalsIgnoreCase(text(row.get("attribute1"))));
				terms.add(term);
			}
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("defaults", defaults);
		result.put("terms", terms);
		result.put("saveable", saveable(tab));
		return result;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> preview(String view, Map<String, Object> body) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(view);
		Map<String, Object> request = body == null ? Map.of() : body;
		return calculate(module, tab, maps(request.get("rows")));
	}

	@Transactional
	public Map<String, Object> save(String view, Map<String, Object> body) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(view);
		if (!saveable(tab)) {
			throw new InvalidRequestException(module.message("notSaveable", tab.prompt() + " is download only."));
		}
		TableSchema schema = schema(module);
		Prepared prepared = prepare(module, tab, body);
		Long tenantId = support.tenant();
		String type = type(tab);
		String reference = reference(tab, prepared.values());
		if (!StringUtils.hasText(reference)) {
			throw new InvalidRequestException(module.message("referenceRequired", "The reference number is required."));
		}
		Map<String, Object> existing = first("SELECT * FROM " + TableSchemaService.quote(schema.tableName())
				+ " WHERE tenant_id = ? AND quotation_type = ? AND LOWER(TRIM(ref_work_order_no)) = LOWER(TRIM(?))"
				+ " ORDER BY " + TableSchemaService.quote(schema.idColumn()) + " DESC LIMIT 1", tenantId, type, reference);
		boolean overwrite = Boolean.TRUE.equals(map(body).get("overwrite"));
		if (existing != null && !overwrite) {
			throw new InvalidRequestException(module.message("duplicate",
					"A quotation with this reference number already exists. Open it from search to update."));
		}
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("ref_work_order_no", reference);
		row.put("safe_ref_work_order_no", reference.replaceAll("[^A-Za-z0-9._-]+", "_"));
		row.put("quotation_type", type);
		row.put("quotation_no", reference);
		row.put("quotation_json", config.write(prepared.document()));
		row.put("file_name", fileName(tab, reference));
		row.put("file_type", "application/rtf");
		row.put("date_and_time", LocalDateTime.now());
		row.put("created_date", LocalDateTime.now());
		Long userId = currentUser.requireCurrentUserId();
		Object id;
		if (existing != null) {
			id = existing.get(schema.idColumn());
			store.update(schema, id, row, userId);
		} else {
			id = store.insert(schema, row, tenantId, userId);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("id", id);
		result.put("fileName", row.get("file_name"));
		result.put("message", existing != null ? module.message("updated", "Quotation updated successfully!")
				: module.message("saved", "Quotation saved successfully!"));
		return result;
	}

	@Transactional(readOnly = true)
	public List<Map<String, Object>> list(String search, String view) {
		Module module = config.load(ENTITY);
		TableSchema schema = schema(module);
		List<Object> args = new ArrayList<>(List.of(support.tenant()));
		String sql = "SELECT * FROM " + TableSchemaService.quote(schema.tableName()) + " WHERE tenant_id = ?";
		if (StringUtils.hasText(view)) {
			sql += " AND quotation_type = ?";
			args.add(type(module.tab(view)));
		}
		if (StringUtils.hasText(search)) {
			sql += " AND ref_work_order_no ILIKE ?";
			args.add("%" + search.trim() + "%");
		}
		sql += " ORDER BY " + TableSchemaService.quote(schema.idColumn()) + " DESC";
		Map<String, String> typeNames = new LinkedHashMap<>();
		for (Tab tab : module.tabs()) {
			if (StringUtils.hasText(tab.attr("typeCode"))) {
				typeNames.put(tab.attr("typeCode"), tab.prompt());
			}
		}
		List<Map<String, Object>> out = new ArrayList<>();
		for (Map<String, Object> row : support.jdbc().queryForList(sql, args.toArray())) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("id", row.get(schema.idColumn()));
			item.put("reference", row.get("ref_work_order_no"));
			item.put("type", row.get("quotation_type"));
			item.put("typeName", typeNames.getOrDefault(text(row.get("quotation_type")), text(row.get("quotation_type"))));
			item.put("fileName", row.get("file_name"));
			item.put("savedOn", text(row.get("date_and_time")));
			item.put("hasDocument", StringUtils.hasText(text(row.get("quotation_json"))) || row.get("file_path") != null);
			out.add(item);
		}
		return out;
	}

	@Transactional(readOnly = true)
	public Map<String, Object> get(Long id) {
		Module module = config.load(ENTITY);
		TableSchema schema = schema(module);
		Map<String, Object> row = row(module, schema, id);
		Map<String, Object> document = config.json(row.get("quotation_json"));
		Map<String, Object> result = new LinkedHashMap<>(document);
		result.put("id", id);
		result.put("view", viewOf(module, text(row.get("quotation_type"))));
		return result;
	}

	@Transactional(readOnly = true)
	public Document rtf(Long id) {
		Module module = config.load(ENTITY);
		TableSchema schema = schema(module);
		Map<String, Object> row = row(module, schema, id);
		Map<String, Object> document = config.json(row.get("quotation_json"));
		if (document.isEmpty()) {
			throw new InvalidRequestException(module.message("noDocument", "This quotation has no printable document."));
		}
		Tab tab = module.tab(viewOf(module, text(row.get("quotation_type"))));
		return render(module, tab, document, text(row.get("file_name")));
	}

	@Transactional(readOnly = true)
	public Document rtfPreview(String view, Map<String, Object> body) {
		Module module = config.load(ENTITY);
		Tab tab = module.tab(view);
		Prepared prepared = prepare(module, tab, body);
		String reference = reference(tab, prepared.values());
		return render(module, tab, prepared.document(), fileName(tab, StringUtils.hasText(reference) ? reference : "draft"));
	}

	private record Prepared(Map<String, Object> values, Map<String, Object> document) {
	}

	private Prepared prepare(Module module, Tab tab, Map<String, Object> body) {
		Map<String, Object> request = body == null ? Map.of() : body;
		Map<String, Object> raw = map(request.get("values"));
		Map<String, Object> values = new LinkedHashMap<>();
		for (Field field : tab.fields()) {
			if ("COLUMN".equalsIgnoreCase(field.position())) {
				continue;
			}
			Object value = config.check(field, raw.get(field.javaName()), "");
			values.put(field.javaName(), value instanceof LocalDate date ? date.toString() : value);
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		List<Map<String, Object>> rawRows = maps(request.get("rows"));
		for (int i = 0; i < rawRows.size(); i++) {
			Map<String, Object> item = rawRows.get(i);
			if (blank(tab, item)) {
				continue;
			}
			Map<String, Object> clean = new LinkedHashMap<>();
			for (Field field : tab.at("COLUMN")) {
				if ("amount".equalsIgnoreCase(field.attr("role"))) {
					continue;
				}
				Object value = config.check(field, item.get(field.javaName()), "Row " + (i + 1) + ": ");
				clean.put(field.javaName(), value instanceof LocalDate date ? date.toString() : value);
			}
			rows.add(clean);
		}
		int minRows = decimal(tab.attr("minRows")) == null ? 1 : decimal(tab.attr("minRows")).intValue();
		if (rows.size() < minRows) {
			throw new InvalidRequestException(module.message("noRows", "Please add at least one item."));
		}
		List<Map<String, Object>> terms = new ArrayList<>();
		for (Map<String, Object> term : maps(request.get("terms"))) {
			String text = text(term.get("text"));
			if (StringUtils.hasText(text) && !Boolean.FALSE.equals(term.get("checked"))) {
				Map<String, Object> clean = new LinkedHashMap<>();
				clean.put("text", text);
				terms.add(clean);
			}
		}
		Map<String, Object> calc = calculate(module, tab, rows);
		Map<String, Object> document = new LinkedHashMap<>();
		document.put("values", values);
		document.put("rows", calc.get("rows"));
		document.put("terms", terms);
		document.put("totals", calc.get("totals"));
		document.put("amountInWords", calc.get("amountInWords"));
		return new Prepared(values, document);
	}

	private Map<String, Object> calculate(Module module, Tab tab, List<Map<String, Object>> rows) {
		String qty = role(tab, "qty");
		String rate = role(tab, "rate");
		String amountName = role(tab, "amount");
		List<Map<String, Object>> out = new ArrayList<>();
		BigDecimal total = BigDecimal.ZERO;
		for (Map<String, Object> row : rows) {
			Map<String, Object> item = new LinkedHashMap<>(row);
			if (amountName != null && rate != null) {
				BigDecimal value = qty == null ? num(row.get(rate)) : num(row.get(qty)).multiply(num(row.get(rate)));
				value = value.setScale(2, RoundingMode.HALF_UP);
				item.put(amountName, value);
				total = total.add(value);
			}
			out.add(item);
		}
		Map<String, Object> totals = new LinkedHashMap<>();
		totals.put("total", total.setScale(2, RoundingMode.HALF_UP));
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("rows", out);
		result.put("totals", totals);
		result.put("amountInWords", amountName == null ? "" : AmountWords.of(total, map(module.attrs().get("words"))));
		return result;
	}

	private Document render(Module module, Tab tab, Map<String, Object> document, String fileName) {
		Map<String, Object> values = map(document.get("values"));
		RtfDocument doc = new RtfDocument();
		int w = doc.width();
		List<Field> company = tab.at("COMPANY");
		if (!company.isEmpty()) {
			boolean firstLine = true;
			for (Field field : company) {
				String value = text(values.get(field.javaName()));
				if (!StringUtils.hasText(value)) {
					continue;
				}
				if (firstLine) {
					doc.coloredHeading(value.toUpperCase(Locale.ROOT), 30, 'c');
					firstLine = false;
				} else {
					doc.muted(labelled(field, value), 'c');
				}
			}
		}
		doc.heading(tab.label("docTitle", tab.prompt().toUpperCase(Locale.ROOT)), 28, 'c');
		List<Field> header = tab.at("HEADER");
		int[] pair = RtfDocument.split(w, 2, 3, 2, 3);
		for (int i = 0; i < header.size(); i += 2) {
			Field left = header.get(i);
			Field right = i + 1 < header.size() ? header.get(i + 1) : null;
			doc.row(List.of(Cell.of(left.prompt(), pair[0]).bold().shade(RtfDocument.SHADE_LIGHT),
					Cell.of(valueText(left, values), pair[1]),
					Cell.of(right == null ? "" : right.prompt(), pair[2]).bold().shade(RtfDocument.SHADE_LIGHT),
					Cell.of(right == null ? "" : valueText(right, values), pair[3])));
		}
		List<Field> to = tab.at("TO");
		if (!to.isEmpty()) {
			doc.space();
			doc.paragraph(tab.label("to", "To,"), 'l', true, 20);
			for (Field field : to) {
				String value = valueText(field, values);
				if (StringUtils.hasText(value)) {
					doc.paragraph(labelled(field, value), 'l', false, 20);
				}
			}
		}
		for (Field field : tab.at("SUBJECT")) {
			String value = valueText(field, values);
			if (StringUtils.hasText(value)) {
				doc.paragraph(field.prompt() + ": " + value, 'l', true, 20);
			}
		}
		doc.space();
		List<Field> columns = tab.at("COLUMN");
		int[] parts = new int[columns.size() + 1];
		parts[0] = 6;
		char[] aligns = new char[columns.size() + 1];
		aligns[0] = 'c';
		List<String> head = new ArrayList<>(List.of(tab.label("sNo", "S.No")));
		for (int i = 0; i < columns.size(); i++) {
			Field column = columns.get(i);
			BigDecimal width = decimal(column.attr("width"));
			parts[i + 1] = width == null ? 12 : width.intValue();
			aligns[i + 1] = column.isNumber() || "amount".equalsIgnoreCase(column.attr("role")) ? 'r' : 'l';
			head.add(column.prompt());
		}
		List<List<String>> body = new ArrayList<>();
		int n = 1;
		for (Map<String, Object> row : maps(document.get("rows"))) {
			List<String> cells = new ArrayList<>(List.of(String.valueOf(n++)));
			for (Field column : columns) {
				Object value = row.get(column.javaName());
				if ("amount".equalsIgnoreCase(column.attr("role")) || "rate".equalsIgnoreCase(column.attr("role"))) {
					cells.add(amount(value));
				} else if (column.isNumber()) {
					cells.add(value == null ? "" : num(value).stripTrailingZeros().toPlainString());
				} else {
					cells.add(text(value));
				}
			}
			body.add(cells);
		}
		int[] widths = RtfDocument.split(w, parts);
		doc.table(widths, head, body, aligns);
		if (role(tab, "amount") != null) {
			int[] total = RtfDocument.split(w, 8, 2);
			doc.row(List.of(Cell.of(tab.label("total", "TOTAL"), total[0]).right().bold().shade(RtfDocument.SHADE_DARK),
					Cell.of(amount(map(document.get("totals")).get("total")), total[1]).right().bold().shade(RtfDocument.SHADE_DARK)));
			doc.row(List.of(Cell.of(tab.label("words", "Amount in words") + ": " + text(document.get("amountInWords")), w)
					.bold().shade(RtfDocument.SHADE_LIGHT)));
		}
		List<Map<String, Object>> terms = maps(document.get("terms"));
		if (!terms.isEmpty()) {
			doc.space();
			doc.paragraph(tab.label("terms", "Terms & Conditions"), 'l', true, 22);
			int t = 1;
			for (Map<String, Object> term : terms) {
				doc.paragraph(t++ + ". " + text(term.get("text")), 'j', false, 19);
			}
		}
		List<Field> bank = tab.at("BANK");
		if (!bank.isEmpty()) {
			doc.space();
			doc.paragraph(tab.label("bank", "Bank Details"), 'l', true, 22);
			int[] two = RtfDocument.split(w, 3, 7);
			for (Field field : bank) {
				doc.row(List.of(Cell.of(field.prompt(), two[0]).bold().shade(RtfDocument.SHADE_LIGHT),
						Cell.of(valueText(field, values), two[1])));
			}
		}
		List<Field> sign = tab.at("SIGN");
		if (!sign.isEmpty()) {
			doc.space();
			String companyName = company.isEmpty() ? "" : text(values.get(company.get(0).javaName()));
			if (StringUtils.hasText(companyName)) {
				doc.paragraph(tab.label("for", "For") + " " + companyName, 'r', true, 20);
			}
			doc.space();
			doc.space();
			for (Field field : sign) {
				String value = valueText(field, values);
				if (StringUtils.hasText(value)) {
					doc.paragraph(labelled(field, value), 'r', false, 20);
				}
			}
		}
		for (Field field : tab.at("FOOTER")) {
			String value = valueText(field, values);
			if (StringUtils.hasText(value)) {
				doc.muted(value, 'c');
			}
		}
		return new Document(fileName, doc.bytes());
	}

	private static String labelled(Field field, String value) {
		return "Y".equalsIgnoreCase(field.attr("showLabel")) ? field.prompt() + ": " + value : value;
	}

	private static String valueText(Field field, Map<String, Object> values) {
		Object value = values.get(field.javaName());
		return field.isDate() ? display(value) : text(value);
	}

	private Object defaultOf(Field field, Map<String, Object> provider) {
		String source = field.attr("source");
		if ("today".equalsIgnoreCase(source)) {
			return LocalDate.now().toString();
		}
		if (source.startsWith("provider.")) {
			String value = text(provider.get(source.substring("provider.".length())));
			return StringUtils.hasText(value) ? value : null;
		}
		String value = field.attr("defaultValue");
		return StringUtils.hasText(value) ? value : null;
	}

	private Map<String, Object> provider(Long tenantId) {
		try {
			return billing.providerFor(config.load(BillingInvoices.ENTITY), tenantId);
		} catch (InvalidRequestException ex) {
			return Map.of();
		}
	}

	private static boolean saveable(Tab tab) {
		return !"N".equalsIgnoreCase(tab.attr("saveable"));
	}

	private static String type(Tab tab) {
		String code = tab.attr("typeCode");
		return StringUtils.hasText(code) ? code : tab.name().toUpperCase(Locale.ROOT);
	}

	private static String viewOf(Module module, String type) {
		for (Tab tab : module.tabs()) {
			if (type.equalsIgnoreCase(tab.attr("typeCode")) && StringUtils.hasText(tab.attr("view"))) {
				return tab.attr("view");
			}
		}
		throw new InvalidRequestException(module.message("unknownType", "This quotation type is no longer set up."));
	}

	private static String reference(Tab tab, Map<String, Object> values) {
		String key = tab.attr("referenceField");
		return StringUtils.hasText(key) ? text(values.get(key)) : "";
	}

	private static String fileName(Tab tab, String reference) {
		String prefix = tab.attr("filePrefix");
		return ((StringUtils.hasText(prefix) ? prefix : tab.name()) + "_" + reference).replaceAll("[^A-Za-z0-9._-]+", "_") + ".rtf";
	}

	private static String role(Tab tab, String role) {
		for (Field field : tab.at("COLUMN")) {
			if (role.equalsIgnoreCase(field.attr("role"))) {
				return field.javaName();
			}
		}
		return null;
	}

	private static boolean blank(Tab tab, Map<String, Object> row) {
		for (Field field : tab.at("COLUMN")) {
			if (!"amount".equalsIgnoreCase(field.attr("role")) && StringUtils.hasText(text(row.get(field.javaName())))) {
				return false;
			}
		}
		return true;
	}

	private Map<String, Object> row(Module module, TableSchema schema, Long id) {
		if (id == null) {
			throw new InvalidRequestException(module.message("selectQuotation", "Select a quotation."));
		}
		Map<String, Object> row = first("SELECT * FROM " + TableSchemaService.quote(schema.tableName()) + " WHERE "
				+ TableSchemaService.quote(schema.idColumn()) + " = ? AND tenant_id = ?", id, support.tenant());
		if (row == null) {
			throw new InvalidRequestException(module.message("notFound", "Quotation not found."));
		}
		return row;
	}

	private Map<String, Object> first(String sql, Object... args) {
		List<Map<String, Object>> rows = support.jdbc().queryForList(sql, args);
		return rows.isEmpty() ? null : rows.get(0);
	}

	private TableSchema schema(Module module) {
		String table = module.table("tableName", "quotations_order");
		if (!support.tableExists(table)) {
			throw new InvalidRequestException("The table " + table + " is not set up yet.");
		}
		TableSchema schema = support.schema(table);
		for (String column : List.of("tenant_id", "ref_work_order_no", "quotation_type", "quotation_json")) {
			if (!schema.hasColumn(column)) {
				throw new InvalidRequestException("The table " + table + " needs a " + column + " column.");
			}
		}
		return schema;
	}
}
