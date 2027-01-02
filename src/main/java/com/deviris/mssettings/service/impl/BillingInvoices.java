package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.CurrentUserService;
import com.deviris.mssettings.service.impl.ConfigModule.Field;
import com.deviris.mssettings.service.impl.ConfigModule.Module;
import com.deviris.mssettings.service.impl.ConfigModule.Tab;
import com.deviris.mssettings.service.impl.ProductionSetup.ModuleSetup;
import com.deviris.mssettings.service.impl.RtfDocument.Cell;
import com.deviris.mssettings.service.impl.TableSchemaService.TableSchema;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.deviris.mssettings.service.impl.ConfigModule.dateText;
import static com.deviris.mssettings.service.impl.ConfigModule.decimal;
import static com.deviris.mssettings.service.impl.ConfigModule.map;
import static com.deviris.mssettings.service.impl.ConfigModule.maps;
import static com.deviris.mssettings.service.impl.ReportSupport.asLong;
import static com.deviris.mssettings.service.impl.ReportSupport.placeholders;
import static com.deviris.mssettings.service.impl.ReportSupport.text;

@Service
public class BillingInvoices {

	static final String ENTITY = "BILLING_INVOICE";
	private static final String INVOICE = "invoice";
	private static final String ABSTRACT = "abstract";
	private static final String CLIENT = "clientFormat";
	private static final BigDecimal THOUSAND = new BigDecimal("1000");
	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private final ConfigModule config;
	private final ReportSupport support;
	private final ProductionStore store;
	private final CurrentUserService currentUser;

	public BillingInvoices(ConfigModule config, ReportSupport support, ProductionStore store,
			CurrentUserService currentUser) {
		this.config = config;
		this.support = support;
		this.store = store;
		this.currentUser = currentUser;
	}

	record Tax(String code, BigDecimal cgst, BigDecimal sgst, BigDecimal igst) {
	}

	record Context(Module module, Long tenantId, Map<String, Object> order, Map<String, Object> provider,
			Map<String, Object> receiver, Tax tax, List<String> raNumbers) {
	}

	@Transactional(readOnly = true)
	public Map<String, Object> invoice(Long orderId, String raNo) {
		Context ctx = context(orderId);
		String ra = requireRa(ctx, raNo);
		Map<String, Object> saved = saved(ctx, ra);
		Map<String, Object> result = base(ctx, ra, saved);
		if (saved != null && StringUtils.hasText(text(saved.get("lines_json")))) {
			List<Map<String, Object>> rows = maps(config.json("{\"rows\":" + saved.get("lines_json") + "}").get("rows"));
			result.put("rows", rows);
			result.put("totals", totals(ctx, subtotal(rows)));
		} else {
			List<Map<String, Object>> rows = rows(ctx, List.of(ra));
			result.put("rows", rows);
			result.put("totals", totals(ctx, subtotal(rows)));
		}
		Map<String, Object> totals = map(result.get("totals"));
		result.put("amountInWords", AmountWords.of(decimal(totals.get("grandTotal")), map(ctx.module().attrs().get("words"))));
		List<Map<String, Object>> taxLines = new ArrayList<>();
		for (String[] line : taxLines(ctx, ctx.module().tab(INVOICE), totals)) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("label", line[0]);
			item.put("value", line[1]);
			taxLines.add(item);
		}
		result.put("taxLines", taxLines);
		return result;
	}

	@Transactional
	public Map<String, Object> saveInvoice(Map<String, Object> body) {
		Map<String, Object> request = body == null ? Map.of() : body;
		Context ctx = context(asLong(request.get("orderId")));
		String ra = requireRa(ctx, text(request.get("raNo")));
		Tab tab = ctx.module().tab(INVOICE);
		Map<String, Object> values = map(request.get("values"));
		Map<String, Object> clean = new LinkedHashMap<>();
		for (Field field : tab.fields()) {
			if ("HEADER".equals(field.position()) || "FOOTER".equals(field.position())) {
				clean.put(field.javaName(), config.check(field, values.get(field.javaName()), ""));
			}
		}
		Object from = clean.get("serviceFromDate");
		Object to = clean.get("serviceToDate");
		if (from instanceof LocalDate f && to instanceof LocalDate t && t.isBefore(f)) {
			throw new InvalidRequestException(ctx.module().message("periodOrder", "Service To date cannot be before Service From date."));
		}
		List<Map<String, Object>> rows = rows(ctx, List.of(ra));
		if (rows.isEmpty()) {
			throw new InvalidRequestException(ctx.module().message("noLines", "This work order has no lines to bill."));
		}
		Map<String, Object> totals = totals(ctx, subtotal(rows));
		TableSchema schema = schema(ctx);
		String number = text(clean.get("invoiceNumber"));
		Map<String, Object> existing = saved(ctx, ra);
		Object existingId = existing == null ? null : existing.get(schema.idColumn());
		List<Object> args = new ArrayList<>(List.of(ctx.tenantId(), number));
		String dupSql = "SELECT COUNT(*) FROM " + TableSchemaService.quote(schema.tableName())
				+ " WHERE tenant_id = ? AND LOWER(TRIM(invoice_number)) = LOWER(TRIM(?))";
		if (existingId != null) {
			dupSql += " AND " + TableSchemaService.quote(schema.idColumn()) + " <> ?";
			args.add(existingId);
		}
		Integer dup = support.jdbc().queryForObject(dupSql, Integer.class, args.toArray());
		if (dup != null && dup > 0) {
			throw new InvalidRequestException(ctx.module().message("duplicateInvoice",
					"Invoice No " + number + " is already used. Please enter a different Invoice No."));
		}
		Map<String, Object> row = new LinkedHashMap<>();
		for (Field field : tab.fields()) {
			if (field.column() != null && clean.containsKey(field.javaName())) {
				Object value = clean.get(field.javaName());
				row.put(field.column(), value instanceof LocalDate date ? date.toString() : value);
			}
		}
		row.put("order_id", ctx.order().get("orderId"));
		row.put("work_order", ctx.order().get("workOrder"));
		row.put("client_name", StringUtils.hasText(text(ctx.receiver().get("name"))) ? ctx.receiver().get("name") : "-");
		row.put("client_id", ctx.receiver().get("clientId"));
		row.put("ra_no", ra);
		row.put("total_before_tax", totals.get("subtotal"));
		row.put("cgst_9", totals.get("cgst"));
		row.put("sgst_9", totals.get("sgst"));
		row.put("igst", totals.get("igst"));
		row.put("total_tax_gst", totals.get("totalTax"));
		row.put("total_after_tax", totals.get("grandTotal"));
		row.put("tax_code", ctx.tax().code());
		row.put("cgst_rate", ctx.tax().cgst());
		row.put("sgst_rate", ctx.tax().sgst());
		row.put("igst_rate", ctx.tax().igst());
		row.put("lines_json", config.write(rows));
		row.put("invoice_file_name", fileName(ctx, number, "rtf"));
		Long userId = currentUser.requireCurrentUserId();
		Object id;
		if (existingId != null) {
			store.update(schema, existingId, row, userId);
			id = existingId;
		} else {
			id = store.insert(schema, row, ctx.tenantId(), userId);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("id", id);
		result.put("saved", true);
		result.put("fileName", row.get("invoice_file_name"));
		result.put("message", ctx.module().message("invoiceSaved", "Invoice saved successfully."));
		return result;
	}

	@Transactional(readOnly = true)
	public List<Map<String, Object>> invoices(Long orderId) {
		Module module = config.load(ENTITY);
		Long tenantId = support.tenant();
		TableSchema schema = schema(module);
		List<Object> args = new ArrayList<>(List.of(tenantId));
		String sql = "SELECT * FROM " + TableSchemaService.quote(schema.tableName()) + " WHERE tenant_id = ?";
		if (orderId != null) {
			sql += " AND order_id = ?";
			args.add(orderId);
		}
		sql += " ORDER BY " + TableSchemaService.quote(schema.idColumn()) + " DESC";
		List<Map<String, Object>> out = new ArrayList<>();
		for (Map<String, Object> row : support.jdbc().queryForList(sql, args.toArray())) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("id", row.get(schema.idColumn()));
			item.put("orderId", row.get("order_id"));
			item.put("workOrder", row.get("work_order"));
			item.put("clientName", row.get("client_name"));
			item.put("raNo", row.get("ra_no"));
			item.put("invoiceNumber", row.get("invoice_number"));
			item.put("invoiceDate", dateText(row.get("invoice_date")));
			item.put("totalBeforeTax", row.get("total_before_tax"));
			item.put("totalTax", row.get("total_tax_gst"));
			item.put("totalAfterTax", row.get("total_after_tax"));
			out.add(item);
		}
		return out;
	}

	@Transactional(readOnly = true)
	public Document invoiceRtf(Long orderId, String raNo) {
		Context ctx = context(orderId);
		String ra = requireRa(ctx, raNo);
		Map<String, Object> saved = saved(ctx, ra);
		if (saved == null) {
			throw new InvalidRequestException(ctx.module().message("saveFirst", "Please save the invoice for this RA No first."));
		}
		Map<String, Object> data = invoice(orderId, ra);
		Tab tab = ctx.module().tab(INVOICE);
		Map<String, Object> inv = map(data.get("saved"));
		Map<String, Object> totals = map(data.get("totals"));
		Map<String, Object> provider = ctx.provider();
		Map<String, Object> receiver = ctx.receiver();
		Map<String, Object> order = ctx.order();
		RtfDocument doc = new RtfDocument();
		int w = doc.width();
		letterhead(doc, provider, w);
		doc.coloredHeading(tab.label("title", "TAX INVOICE"), 30, 'c');
		doc.muted(tab.label("copy", "ORIGINAL FOR RECIPIENT"), 'c');
		int[] half = RtfDocument.split(w, 1, 1);
		int[] lbl = RtfDocument.split(half[0], 2, 3);
		rowPair(doc, lbl, tab.label("provider", "Name of the Service Provider"), text(provider.get("companyName")),
				tab.label("receiver", "Name of the Service Receiver"), text(receiver.get("name")));
		rowPair(doc, lbl, tab.label("address", "Address"), text(provider.get("address")),
				tab.label("address", "Address"), text(receiver.get("address")));
		rowPair(doc, lbl, tab.label("gst", "GST Registration No"), text(provider.get("gstNo")),
				tab.label("gst", "GST Registration No"), text(receiver.get("gstNo")));
		rowPair(doc, lbl, tab.label("pan", "IT PAN No"), text(provider.get("panNo")),
				tab.label("pan", "IT PAN No"), text(receiver.get("panNo")));
		doc.space();
		rowPair(doc, lbl, tab.label("contact", "Contact Details"), text(provider.get("contactPerson")),
				tab.label("reverseCharge", "Reverse Charge"), yesNo(order.get("rcmApplicable"), ctx.module()));
		rowPair(doc, lbl, tab.label("mobile", "Mobile No"), text(provider.get("contactNumber")),
				promptOf(tab, "invoiceNumber", "Invoice No"), text(inv.get("invoiceNumber")));
		rowPair(doc, lbl, promptOf(tab, "residenceTelephone", "Telephone No (Resi)"), text(inv.get("residenceTelephone")),
				promptOf(tab, "invoiceDate", "Invoice Date"), display(inv.get("invoiceDate")));
		rowPair(doc, lbl, promptOf(tab, "officeTelephone", "Telephone No (Off)"), text(inv.get("officeTelephone")),
				tab.label("raNo", "RA Bill No"), ra);
		rowPair(doc, lbl, tab.label("email", "E Mail ID"), text(provider.get("email")),
				tab.label("period", "Service Rendered Period"),
				display(inv.get("serviceFromDate")) + " " + tab.label("to", "to") + " " + display(inv.get("serviceToDate")));
		rowPair(doc, lbl, tab.label("workOrder", "W.O No"), text(order.get("workOrder")),
				tab.label("workOrderDate", "W.O Date"), display(order.get("workOrderDate")));
		rowPair(doc, lbl, tab.label("costCentre", "Cost Centre"), text(order.get("department")),
				promptOf(tab, "placeOfServiceRendered", "Place of Service Rendered"), text(inv.get("placeOfServiceRendered")));
		doc.space();
		List<Field> columns = tab.at("COLUMN");
		int[] widths = RtfDocument.split(w, columnParts(columns));
		List<String> header = columns.stream().map(Field::prompt).toList();
		List<List<String>> body = new ArrayList<>();
		char[] aligns = new char[columns.size()];
		for (int i = 0; i < columns.size(); i++) {
			aligns[i] = columns.get(i).isNumber() ? 'r' : 'l';
		}
		for (Map<String, Object> row : maps(data.get("rows"))) {
			List<String> cells = new ArrayList<>();
			for (Field column : columns) {
				cells.add(cellText(row, column));
			}
			body.add(cells);
		}
		doc.table(widths, header, body, aligns);
		int[] sum = RtfDocument.split(w, 7, 3);
		for (String[] line : taxLines(ctx, tab, totals)) {
			doc.row(List.of(Cell.of(line[0], sum[0]).right().bold(), Cell.of(line[1], sum[1]).right().bold()));
		}
		doc.row(List.of(Cell.of(tab.label("words", "Rupees in words") + ": " + text(data.get("amountInWords")), w).bold().shade(RtfDocument.SHADE_LIGHT)));
		doc.space();
		doc.row(List.of(Cell.of(promptOf(tab, "remarks", "Remarks") + ": " + text(inv.get("remarks")), w)));
		doc.space();
		int[] sign = RtfDocument.split(w, 1, 1, 1);
		doc.row(List.of(Cell.of(promptOf(tab, "preparedBy", "Prepared by") + "\n" + text(inv.get("preparedBy")), sign[0]),
				Cell.of(promptOf(tab, "checkedBy", "Checked by") + "\n" + text(inv.get("checkedBy")), sign[1]),
				Cell.of(tab.label("for", "For") + " " + text(provider.get("companyName")) + "\n\n\n"
						+ tab.label("signature", "Signature of Authorised Agent"), sign[2]).center()));
		footer(doc, provider, tab);
		return new Document(fileName(ctx, text(inv.get("invoiceNumber")), "rtf"), doc.bytes());
	}

	@Transactional(readOnly = true)
	public Map<String, Object> abstractData(Long orderId, String raNo) {
		Context ctx = context(orderId);
		String ra = requireRa(ctx, raNo);
		int index = ctx.raNumbers().indexOf(ra);
		List<String> previous = index > 0 ? ctx.raNumbers().subList(0, index) : List.of();
		List<Map<String, Object>> present = rows(ctx, List.of(ra));
		List<Map<String, Object>> before = previous.isEmpty() ? List.of() : rows(ctx, previous);
		Map<Long, Map<String, Object>> beforeByLine = new LinkedHashMap<>();
		before.forEach(row -> beforeByLine.put(asLong(row.get("lineId")), row));
		List<Map<String, Object>> rows = new ArrayList<>();
		BigDecimal prevSub = BigDecimal.ZERO;
		BigDecimal presSub = BigDecimal.ZERO;
		for (Map<String, Object> row : present) {
			Map<String, Object> prior = beforeByLine.getOrDefault(asLong(row.get("lineId")), Map.of());
			BigDecimal rate = num(row.get("rate"));
			BigDecimal qtyPrev = num(prior.get("qty"));
			BigDecimal qtyPres = num(row.get("qty"));
			BigDecimal amtPrev = money(qtyPrev.multiply(rate));
			BigDecimal amtPres = money(qtyPres.multiply(rate));
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("lineId", row.get("lineId"));
			out.put("serNo", row.get("serNo"));
			out.put("serviceCode", row.get("serviceCode"));
			out.put("serviceDesc", row.get("serviceDesc"));
			out.put("description", row.get("description"));
			out.put("uom", row.get("uom"));
			out.put("totalQty", row.get("orderQty"));
			out.put("rate", rate);
			out.put("qtyPrevious", qtyPrev);
			out.put("amountPrevious", amtPrev);
			out.put("qtyPresent", qtyPres);
			out.put("amountPresent", amtPres);
			out.put("qtyCumulative", qty(qtyPrev.add(qtyPres)));
			out.put("amountCumulative", amtPrev.add(amtPres));
			rows.add(out);
			prevSub = prevSub.add(amtPrev);
			presSub = presSub.add(amtPres);
		}
		Map<String, Object> saved = saved(ctx, ra);
		Map<String, Object> result = base(ctx, ra, saved);
		result.put("previousRaNumbers", previous);
		result.put("rows", rows);
		Map<String, Object> summary = new LinkedHashMap<>();
		summary.put("previous", totals(ctx, prevSub));
		summary.put("present", totals(ctx, presSub));
		summary.put("cumulative", totals(ctx, prevSub.add(presSub)));
		result.put("summary", summary);
		List<Map<String, Object>> summaryLines = new ArrayList<>();
		for (String[] key : abstractLines(ctx, ctx.module().tab(ABSTRACT))) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("label", key[1]);
			item.put("previous", map(summary.get("previous")).get(key[0]));
			item.put("present", map(summary.get("present")).get(key[0]));
			item.put("cumulative", map(summary.get("cumulative")).get(key[0]));
			item.put("strong", key[0].equals("grandTotal") || key[0].equals("subtotal"));
			summaryLines.add(item);
		}
		result.put("summaryLines", summaryLines);
		result.put("signatures", saved == null ? Map.of() : config.json(saved.get("abstract_json")));
		return result;
	}

	@Transactional
	public Map<String, Object> saveAbstract(Map<String, Object> body) {
		return saveExtra(body, ABSTRACT, "abstract_json", "invoice_abstract_file_name", "abstractSaved", "Invoice abstract saved successfully.");
	}

	@Transactional
	public Map<String, Object> saveClientFormat(Map<String, Object> body) {
		return saveExtra(body, CLIENT, "client_format_json", "client_format_file_name", "clientFormatSaved", "Client format saved successfully.");
	}

	private Map<String, Object> saveExtra(Map<String, Object> body, String view, String column, String fileColumn,
			String messageKey, String fallback) {
		Map<String, Object> request = body == null ? Map.of() : body;
		Context ctx = context(asLong(request.get("orderId")));
		String ra = requireRa(ctx, text(request.get("raNo")));
		Map<String, Object> saved = saved(ctx, ra);
		if (saved == null) {
			throw new InvalidRequestException(ctx.module().message("saveFirst", "Please save the invoice for this RA No first."));
		}
		Tab tab = ctx.module().tab(view);
		Map<String, Object> values = map(request.get("values"));
		Map<String, Object> clean = new LinkedHashMap<>();
		for (Field field : tab.fields()) {
			if ("FILTER".equals(field.position()) || "COLUMN".equals(field.position())) {
				continue;
			}
			if (StringUtils.hasText(field.attr("source"))) {
				continue;
			}
			Object value = config.check(field, values.get(field.javaName()), "");
			clean.put(field.javaName(), value instanceof LocalDate date ? date.toString() : value);
		}
		Map<String, Object> docs = map(request.get("documents"));
		if (!docs.isEmpty()) {
			clean.put("documents", docs);
		}
		TableSchema schema = schema(ctx);
		Map<String, Object> row = new LinkedHashMap<>();
		row.put(column, config.write(clean));
		row.put(fileColumn, fileName(ctx, text(saved.get("invoice_number")) + "_" + view, "rtf"));
		store.update(schema, saved.get(schema.idColumn()), row, currentUser.requireCurrentUserId());
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("saved", true);
		result.put("fileName", row.get(fileColumn));
		result.put("message", ctx.module().message(messageKey, fallback));
		return result;
	}

	@Transactional(readOnly = true)
	public Document abstractRtf(Long orderId, String raNo) {
		Map<String, Object> data = abstractData(orderId, raNo);
		Context ctx = context(orderId);
		Tab tab = ctx.module().tab(ABSTRACT);
		String ra = text(data.get("raNo"));
		Map<String, Object> signatures = map(data.get("signatures"));
		RtfDocument doc = new RtfDocument(true);
		int w = doc.width();
		doc.coloredHeading(tab.label("title", "INVOICE ABSTRACT"), 30, 'c');
		doc.paragraph(text(ctx.provider().get("companyName")), 'c', true, 22);
		doc.paragraph(tab.label("workOrder", "Work Order") + ": " + text(ctx.order().get("workOrder")) + "    "
				+ tab.label("date", "Date") + ": " + display(LocalDate.now().toString()) + "    "
				+ tab.label("raBill", "RA Bill No") + ": " + ra + " " + tab.label("finalAbstract", "& Final Abstract"), 'c', false, 20);
		doc.space();
		int[] cols = RtfDocument.split(w, 5, 22, 5, 7, 7, 8, 9, 8, 9, 8, 9);
		String qtyLabel = tab.label("qty", "Qty");
		String amtLabel = tab.label("amount", "Amt");
		doc.row(List.of(head(tab.label("slNo", "SL.NO"), cols[0]), head(tab.label("description", "Description"), cols[1]),
				head(tab.label("uom", "UOM"), cols[2]), head(tab.label("total", "Total"), cols[3]),
				head(tab.label("rate", "Rate"), cols[4]),
				head(tab.label("previous", "Previous Bill"), cols[5] + cols[6]),
				head(tab.label("present", "Present Bill"), cols[7] + cols[8]),
				head(tab.label("cumulative", "Cumulative"), cols[9] + cols[10])));
		doc.row(List.of(head("", cols[0]), head("", cols[1]), head("", cols[2]), head("", cols[3]), head("", cols[4]),
				head(qtyLabel, cols[5]), head(amtLabel, cols[6]), head(qtyLabel, cols[7]), head(amtLabel, cols[8]),
				head(qtyLabel, cols[9]), head(amtLabel, cols[10])));
		for (Map<String, Object> row : maps(data.get("rows"))) {
			doc.row(List.of(Cell.of(text(row.get("serNo")), cols[0]).center(), Cell.of(text(row.get("description")), cols[1]),
					Cell.of(text(row.get("uom")), cols[2]).center(), Cell.of(plain(row.get("totalQty")), cols[3]).right(),
					Cell.of(amount(row.get("rate")), cols[4]).right(), Cell.of(plain3(row.get("qtyPrevious")), cols[5]).right(),
					Cell.of(amount(row.get("amountPrevious")), cols[6]).right(),
					Cell.of(plain3(row.get("qtyPresent")), cols[7]).right().shade(RtfDocument.SHADE_YELLOW).bold(),
					Cell.of(amount(row.get("amountPresent")), cols[8]).right().shade(RtfDocument.SHADE_YELLOW).bold(),
					Cell.of(plain3(row.get("qtyCumulative")), cols[9]).right(),
					Cell.of(amount(row.get("amountCumulative")), cols[10]).right()));
		}
		Map<String, Object> summary = map(data.get("summary"));
		int lead = cols[0] + cols[1] + cols[2] + cols[3] + cols[4];
		for (String[] key : abstractLines(ctx, tab)) {
			boolean strong = key[0].equals("grandTotal") || key[0].equals("subtotal");
			int shade = strong ? RtfDocument.SHADE_DARK : 0;
			doc.row(List.of(Cell.of(key[1], lead).right().bold().shade(shade),
					Cell.of(amount(map(summary.get("previous")).get(key[0])), cols[5] + cols[6]).right().bold().shade(shade),
					Cell.of(amount(map(summary.get("present")).get(key[0])), cols[7] + cols[8]).right().bold().shade(shade),
					Cell.of(amount(map(summary.get("cumulative")).get(key[0])), cols[9] + cols[10]).right().bold().shade(shade)));
		}
		doc.space();
		doc.space();
		List<Field> signs = tab.at("SIGN");
		if (!signs.isEmpty()) {
			List<String> groups = new ArrayList<>();
			Map<String, StringBuilder> text = new LinkedHashMap<>();
			for (Field field : signs) {
				String group = StringUtils.hasText(field.attr("group")) ? field.attr("group") : field.prompt();
				if (!text.containsKey(group)) {
					groups.add(group);
					text.put(group, new StringBuilder(group).append("\n\n"));
				}
				String value = text(signatures.get(field.javaName()));
				if (StringUtils.hasText(value)) {
					text.get(group).append(value).append('\n');
				}
			}
			int[] sw = RtfDocument.split(w, groups.stream().mapToInt(g -> 1).toArray());
			List<Cell> cells = new ArrayList<>();
			for (int i = 0; i < groups.size(); i++) {
				cells.add(Cell.of(text.get(groups.get(i)).append("\n").append(tab.label("signDate", "Signature & Date")).toString(), sw[i]).center());
			}
			doc.row(cells);
		}
		return new Document(fileName(ctx, ra + "_" + tab.label("fileSuffix", "Abstract"), "rtf"), doc.bytes());
	}

	@Transactional(readOnly = true)
	public Map<String, Object> clientFormat(Long orderId, String raNo) {
		Context ctx = context(orderId);
		String ra = requireRa(ctx, raNo);
		Map<String, Object> saved = saved(ctx, ra);
		Map<String, Object> result = base(ctx, ra, saved);
		Tab tab = ctx.module().tab(CLIENT);
		Map<String, Object> totals;
		if (saved != null) {
			totals = new LinkedHashMap<>();
			totals.put("subtotal", saved.get("total_before_tax"));
			totals.put("totalTax", saved.get("total_tax_gst"));
			totals.put("grandTotal", saved.get("total_after_tax"));
		} else {
			totals = totals(ctx, subtotal(rows(ctx, List.of(ra))));
		}
		Map<String, Object> stored = saved == null ? Map.of() : config.json(saved.get("client_format_json"));
		Map<String, Object> sources = new LinkedHashMap<>();
		sources.put("order", ctx.order());
		sources.put("provider", ctx.provider());
		sources.put("receiver", ctx.receiver());
		sources.put("invoice", result.get("saved") == null ? Map.of() : result.get("saved"));
		Map<String, Object> totalText = new LinkedHashMap<>();
		totals.forEach((k, v) -> totalText.put(k, v == null ? "" : amount(v)));
		sources.put("totals", totalText);
		Map<String, Object> extra = new LinkedHashMap<>();
		extra.put("raNo", ra);
		LocalDate invoiceDate = saved == null ? null : localDate(saved.get("invoice_date"));
		extra.put("billMonth", invoiceDate == null ? "" : invoiceDate.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)));
		if (saved != null) {
			extra.put("billPeriod", display(saved.get("service_from_date")) + " " + tab.label("to", "to") + " " + display(saved.get("service_to_date")));
		}
		sources.put("extra", extra);
		Map<String, Object> values = new LinkedHashMap<>();
		for (Field field : tab.fields()) {
			if ("FILTER".equals(field.position())) {
				continue;
			}
			String source = field.attr("source");
			if (StringUtils.hasText(source)) {
				values.put(field.javaName(), resolve(sources, field));
			} else if (stored.containsKey(field.javaName())) {
				values.put(field.javaName(), stored.get(field.javaName()));
			} else {
				values.put(field.javaName(), resolveDefault(sources, field));
			}
		}
		result.put("values", values);
		List<Map<String, Object>> documents = new ArrayList<>();
		Map<String, Object> storedDocs = map(stored.get("documents"));
		for (Map<String, Object> row : support.lookup(tab.attr("documentsLookup"), ctx.tenantId())) {
			String code = ProductionSetup.upper(row.get("lookup_code"));
			Map<String, Object> doc = new LinkedHashMap<>();
			doc.put("code", code);
			doc.put("label", text(row.get("meaning")));
			boolean checked = storedDocs.containsKey(code) ? Boolean.TRUE.equals(storedDocs.get(code))
					|| "Y".equalsIgnoreCase(text(storedDocs.get(code))) || "true".equalsIgnoreCase(text(storedDocs.get(code)))
					: "Y".equalsIgnoreCase(text(row.get("attribute1")));
			doc.put("checked", checked);
			documents.add(doc);
		}
		result.put("documents", documents);
		return result;
	}

	@Transactional(readOnly = true)
	public Document clientFormatRtf(Long orderId, String raNo) {
		Map<String, Object> data = clientFormat(orderId, raNo);
		Context ctx = context(orderId);
		Tab tab = ctx.module().tab(CLIENT);
		Map<String, Object> values = map(data.get("values"));
		RtfDocument doc = new RtfDocument();
		int w = doc.width();
		doc.coloredHeading(tab.label("title", "INVOICE - CLIENT FORMAT"), 30, 'c');
		doc.space();
		List<Field> sheet = tab.at("SHEET");
		int[] four = RtfDocument.split(w, 22, 28, 22, 28);
		for (int i = 0; i < sheet.size(); i++) {
			Field left = sheet.get(i);
			boolean wide = "Y".equalsIgnoreCase(left.attr("wide"));
			if (wide || i == sheet.size() - 1) {
				doc.row(List.of(Cell.of(left.prompt(), four[0]).bold().shade(RtfDocument.SHADE_LIGHT),
						Cell.of(text(values.get(left.javaName())), four[1] + four[2] + four[3])));
				continue;
			}
			Field right = sheet.get(i + 1);
			if ("Y".equalsIgnoreCase(right.attr("wide"))) {
				doc.row(List.of(Cell.of(left.prompt(), four[0]).bold().shade(RtfDocument.SHADE_LIGHT),
						Cell.of(text(values.get(left.javaName())), four[1] + four[2] + four[3])));
				continue;
			}
			doc.row(List.of(Cell.of(left.prompt(), four[0]).bold().shade(RtfDocument.SHADE_LIGHT),
					Cell.of(text(values.get(left.javaName())), four[1]),
					Cell.of(right.prompt(), four[2]).bold().shade(RtfDocument.SHADE_LIGHT),
					Cell.of(text(values.get(right.javaName())), four[3])));
			i++;
		}
		Map<String, Object> inv = map(data.get("saved"));
		if (!inv.isEmpty()) {
			doc.space();
			doc.paragraph(tab.label("systemInvoice", "Invoice Details from System"), 'l', true, 22);
			doc.row(List.of(Cell.of(tab.label("invoiceNo", "Invoice No"), four[0]).bold().shade(RtfDocument.SHADE_LIGHT),
					Cell.of(text(inv.get("invoiceNumber")), four[1]),
					Cell.of(tab.label("invoiceDate", "Invoice Date"), four[2]).bold().shade(RtfDocument.SHADE_LIGHT),
					Cell.of(display(inv.get("invoiceDate")), four[3])));
			doc.row(List.of(Cell.of(tab.label("serviceFrom", "Service From"), four[0]).bold().shade(RtfDocument.SHADE_LIGHT),
					Cell.of(display(inv.get("serviceFromDate")), four[1]),
					Cell.of(tab.label("serviceTo", "Service To"), four[2]).bold().shade(RtfDocument.SHADE_LIGHT),
					Cell.of(display(inv.get("serviceToDate")), four[3])));
			doc.row(List.of(Cell.of(tab.label("place", "Place of Service"), four[0]).bold().shade(RtfDocument.SHADE_LIGHT),
					Cell.of(text(inv.get("placeOfServiceRendered")), four[1] + four[2] + four[3])));
		}
		List<Map<String, Object>> documents = maps(data.get("documents"));
		if (!documents.isEmpty()) {
			doc.space();
			doc.paragraph(tab.label("documents", "Following documents are enclosed with the bill"), 'l', true, 22);
			int[] dw = RtfDocument.split(w, 6, 80, 14);
			int n = 1;
			for (Map<String, Object> item : documents) {
				boolean checked = Boolean.TRUE.equals(item.get("checked"));
				doc.row(List.of(Cell.of(String.valueOf(n++), dw[0]).center(), Cell.of(text(item.get("label")), dw[1]),
						Cell.of(checked ? tab.label("yes", "Yes") : tab.label("no", "No"), dw[2]).center().bold()));
			}
		}
		for (Field field : tab.at("NOTE")) {
			doc.space();
			doc.paragraph(field.prompt(), 'l', true, 22);
			String value = text(values.get(field.javaName()));
			if (StringUtils.hasText(value)) {
				doc.paragraph(value);
			}
		}
		doc.space();
		doc.paragraph(tab.label("certifiedBy", "Certified by user dept."), 'c', false, 20);
		doc.paragraph(tab.label("clientSeal", "Signature & Seal of the Client"), 'c', true, 20);
		return new Document(fileName(ctx, text(data.get("raNo")) + "_" + tab.label("fileSuffix", "Client_Format"), "rtf"), doc.bytes());
	}

	public record Document(String fileName, byte[] bytes) {
	}

	private Object resolve(Map<String, Object> sources, Field field) {
		String first = pick(sources, field.attr("source"));
		String second = StringUtils.hasText(field.attr("source2")) ? pick(sources, field.attr("source2")) : null;
		String template = field.attr("template");
		if (StringUtils.hasText(template)) {
			return template.replace("{1}", first).replace("{2}", second == null ? "" : second);
		}
		if (!StringUtils.hasText(second)) {
			return first;
		}
		if (!StringUtils.hasText(first)) {
			return second;
		}
		String separator = StringUtils.hasText(field.attr("separator")) ? field.attr("separator") : " | ";
		return first + separator + second;
	}

	private Object resolveDefault(Map<String, Object> sources, Field field) {
		String from = field.attr("defaultFrom");
		if (StringUtils.hasText(from)) {
			return pick(sources, from);
		}
		return field.attr("defaultValue");
	}

	private String pick(Map<String, Object> sources, String path) {
		if (!StringUtils.hasText(path)) {
			return "";
		}
		String[] parts = path.split("\\.", 2);
		Map<String, Object> group = map(sources.get(parts[0]));
		if (parts.length < 2) {
			return "";
		}
		Object value = group.get(parts[1]);
		if (parts[1].toLowerCase(Locale.ROOT).contains("date") || parts[1].toLowerCase(Locale.ROOT).contains("upto")) {
			return display(value);
		}
		return text(value);
	}

	private Map<String, Object> base(Context ctx, String ra, Map<String, Object> saved) {
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("raNo", ra);
		result.put("raNumbers", ctx.raNumbers());
		result.put("order", ctx.order());
		result.put("provider", ctx.provider());
		result.put("receiver", ctx.receiver());
		Map<String, Object> tax = new LinkedHashMap<>();
		tax.put("code", ctx.tax().code());
		tax.put("cgstRate", ctx.tax().cgst());
		tax.put("sgstRate", ctx.tax().sgst());
		tax.put("igstRate", ctx.tax().igst());
		result.put("tax", tax);
		result.put("saved", saved == null ? null : savedOut(ctx, saved));
		return result;
	}

	private Map<String, Object> savedOut(Context ctx, Map<String, Object> saved) {
		Map<String, Object> out = new LinkedHashMap<>();
		TableSchema schema = schema(ctx);
		out.put("id", saved.get(schema.idColumn()));
		Tab tab = ctx.module().tab(INVOICE);
		for (Field field : tab.fields()) {
			if (field.column() != null && saved.containsKey(field.column())) {
				Object value = saved.get(field.column());
				out.put(field.javaName(), field.isDate() ? dateText(value) : value);
			}
		}
		out.put("totalBeforeTax", saved.get("total_before_tax"));
		out.put("totalTax", saved.get("total_tax_gst"));
		out.put("totalAfterTax", saved.get("total_after_tax"));
		out.put("abstractFileName", saved.get("invoice_abstract_file_name"));
		out.put("clientFormatFileName", saved.get("client_format_file_name"));
		return out;
	}

	private Context context(Long orderId) {
		if (orderId == null) {
			throw new InvalidRequestException("Please select a Work Order.");
		}
		Module module = config.load(ENTITY);
		Long tenantId = support.tenant();
		List<Map<String, Object>> headers = support.jdbc().queryForList(
				"SELECT * FROM order_header_all WHERE tenant_id = ? AND order_id = ?", tenantId, orderId);
		if (headers.isEmpty()) {
			throw new InvalidRequestException(module.message("orderNotFound", "The selected work order was not found."));
		}
		Map<String, Object> h = headers.get(0);
		Map<String, Object> order = new LinkedHashMap<>();
		order.put("orderId", h.get("order_id"));
		order.put("workOrder", text(h.get("order_number")));
		order.put("workOrderName", text(h.get("work_order_name")));
		order.put("workOrderDate", dateText(h.get("effective_start_date")));
		order.put("validUpto", dateText(h.get("effective_end_date")));
		order.put("department", text(h.get("department")));
		order.put("workLocation", text(h.get("work_location")));
		order.put("currency", text(h.get("currency")));
		order.put("rcmApplicable", h.get("rcm_applicable"));
		order.put("customerPoNumber", text(h.get("customer_po_number")));
		order.put("gstSelection", text(h.get("gst_selection")));
		Map<String, Object> provider = providerFor(module, tenantId);
		Map<String, Object> receiver = receiver(module, h);
		Tax tax = tax(module, tenantId, text(h.get("gst_selection")));
		List<String> ras = raNumbers(tenantId, orderId);
		return new Context(module, tenantId, order, provider, receiver, tax, ras);
	}

	private String requireRa(Context ctx, String raNo) {
		if (!StringUtils.hasText(raNo)) {
			throw new InvalidRequestException(ctx.module().message("selectRa", "Please select an RA Number."));
		}
		String ra = raNo.trim();
		for (String known : ctx.raNumbers()) {
			if (known.equalsIgnoreCase(ra)) {
				return known;
			}
		}
		throw new InvalidRequestException(ctx.module().message("raNotFound", "RA Number " + ra + " has no production for this work order."));
	}

	private List<String> raNumbers(Long tenantId, Long orderId) {
		List<String> parts = new ArrayList<>();
		List<Object> args = new ArrayList<>();
		Set<String> tables = new LinkedHashSet<>();
		for (ModuleSetup module : support.modules(tenantId).values()) {
			if (!module.configured() || !tables.add(module.productionTable())
					|| !support.usable(module.productionTable(), "ra_no", "order_id", "tenant_id")) {
				continue;
			}
			parts.add("SELECT TRIM(ra_no) AS ra FROM " + TableSchemaService.quote(module.productionTable())
					+ " WHERE tenant_id = ? AND order_id = ?");
			args.add(tenantId);
			args.add(orderId);
		}
		if (parts.isEmpty()) {
			return List.of();
		}
		List<String> ras = new ArrayList<>(support.jdbc().queryForList(
				"SELECT DISTINCT ra FROM (" + String.join(" UNION ", parts) + ") u WHERE COALESCE(ra, '') <> ''",
				String.class, args.toArray()));
		ras.sort(ReportSupport::compareRa);
		return ras;
	}

	private List<Map<String, Object>> rows(Context ctx, List<String> ras) {
		Long tenantId = ctx.tenantId();
		Long orderId = asLong(ctx.order().get("orderId"));
		List<Map<String, Object>> lines = support.jdbc().queryForList(
				"SELECT line_id, line_number, line_type, line_type_desc, uom, qty, unit_price, data_module FROM order_lines_all"
						+ " WHERE tenant_id = ? AND order_id = ? ORDER BY line_number, line_id",
				tenantId, orderId);
		lines = new ArrayList<>(lines);
		lines.sort((a, b) -> ReportSupport.compareNatural(text(a.get("line_number")), text(b.get("line_number"))));
		Map<Long, BigDecimal> done = done(ctx, lines, ras);
		boolean lineQty = !"ZERO".equalsIgnoreCase(ctx.module().attr("nonProductionQty"));
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> line : lines) {
			Long lineId = asLong(line.get("line_id"));
			ModuleSetup module = support.setup().module(text(line.get("data_module")), tenantId);
			boolean production = module != null && module.configured();
			BigDecimal quantity;
			if (production) {
				BigDecimal raw = done.getOrDefault(lineId, BigDecimal.ZERO);
				boolean weight = ProductionSetup.WEIGHT.equals(support.setup().uomKind(text(line.get("uom")), tenantId));
				quantity = weight ? raw.divide(THOUSAND, 6, RoundingMode.HALF_UP) : raw;
			} else {
				quantity = lineQty ? num(line.get("qty")) : BigDecimal.ZERO;
			}
			quantity = qty(quantity);
			BigDecimal rate = num(line.get("unit_price"));
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("lineId", lineId);
			row.put("serNo", text(line.get("line_number")));
			row.put("serviceCode", text(line.get("line_type")));
			row.put("serviceDesc", text(line.get("line_type_desc")));
			String code = text(line.get("line_type"));
			String desc = text(line.get("line_type_desc"));
			row.put("description", StringUtils.hasText(code) && StringUtils.hasText(desc) ? "(" + code + ") " + desc
					: StringUtils.hasText(code) ? code : desc);
			row.put("uom", text(line.get("uom")));
			row.put("dataModule", text(line.get("data_module")));
			row.put("orderQty", num(line.get("qty")));
			row.put("qty", quantity);
			row.put("rate", rate);
			row.put("amount", money(quantity.multiply(rate)));
			rows.add(row);
		}
		return rows;
	}

	private Map<Long, BigDecimal> done(Context ctx, List<Map<String, Object>> lines, List<String> ras) {
		Map<Long, BigDecimal> done = new LinkedHashMap<>();
		if (lines.isEmpty() || ras.isEmpty()) {
			return done;
		}
		Long tenantId = ctx.tenantId();
		boolean markTotals = Boolean.TRUE.equals(ctx.module().attrs().get("markTotals"));
		List<Long> lineIds = lines.stream().map(line -> asLong(line.get("line_id"))).toList();
		List<String> parts = new ArrayList<>();
		List<Object> args = new ArrayList<>();
		Set<String> sources = new LinkedHashSet<>();
		for (ModuleSetup module : support.modules(tenantId).values()) {
			if (!module.configured()) {
				continue;
			}
			String table = module.fabrication() && markTotals ? module.qtyLogTable() : module.productionTable();
			String column = module.fabrication() ? "total_marked_wgt" : "total_mark_weight";
			if (!sources.add(table + "." + column) || !support.usable(table, column, "ra_no", "line_id", "tenant_id")) {
				continue;
			}
			parts.add("SELECT line_id, " + TableSchemaService.quote(column) + " AS done FROM " + TableSchemaService.quote(table)
					+ " WHERE tenant_id = ? AND line_id IN (" + placeholders(lineIds.size()) + ") AND UPPER(TRIM(ra_no)) IN ("
					+ placeholders(ras.size()) + ")");
			args.add(tenantId);
			args.addAll(lineIds);
			ras.forEach(ra -> args.add(ra.trim().toUpperCase(Locale.ROOT)));
		}
		if (parts.isEmpty()) {
			return done;
		}
		for (Map<String, Object> row : support.jdbc().queryForList(
				"SELECT line_id, SUM(done) AS done FROM (" + String.join(" UNION ALL ", parts) + ") u GROUP BY line_id",
				args.toArray())) {
			done.put(asLong(row.get("line_id")), num(row.get("done")));
		}
		return done;
	}

	private Map<String, Object> totals(Context ctx, BigDecimal subtotal) {
		BigDecimal sub = money(subtotal);
		BigDecimal cgst = money(sub.multiply(ctx.tax().cgst()).divide(HUNDRED, 6, RoundingMode.HALF_UP));
		BigDecimal sgst = money(sub.multiply(ctx.tax().sgst()).divide(HUNDRED, 6, RoundingMode.HALF_UP));
		BigDecimal igst = money(sub.multiply(ctx.tax().igst()).divide(HUNDRED, 6, RoundingMode.HALF_UP));
		BigDecimal tax = cgst.add(sgst).add(igst);
		Map<String, Object> totals = new LinkedHashMap<>();
		totals.put("subtotal", sub);
		totals.put("cgst", cgst);
		totals.put("sgst", sgst);
		totals.put("igst", igst);
		totals.put("totalTax", tax);
		totals.put("grandTotal", sub.add(tax));
		return totals;
	}

	private List<String[]> abstractLines(Context ctx, Tab tab) {
		List<String[]> keys = new ArrayList<>();
		keys.add(new String[] { "subtotal", tab.label("subtotal", "SUB TOTAL") });
		boolean igst = ctx.tax().igst().signum() > 0;
		if (!igst || ctx.tax().cgst().signum() > 0) {
			keys.add(new String[] { "cgst", taxLabel(tab, "cgst", ctx.tax().cgst()) });
			keys.add(new String[] { "sgst", taxLabel(tab, "sgst", ctx.tax().sgst()) });
		}
		if (igst) {
			keys.add(new String[] { "igst", taxLabel(tab, "igst", ctx.tax().igst()) });
		}
		keys.add(new String[] { "grandTotal", tab.label("grandTotal", "TOTAL") });
		return keys;
	}

	private static BigDecimal subtotal(List<Map<String, Object>> rows) {
		BigDecimal sum = BigDecimal.ZERO;
		for (Map<String, Object> row : rows) {
			sum = sum.add(num(row.get("amount")));
		}
		return sum;
	}

	private List<String[]> taxLines(Context ctx, Tab tab, Map<String, Object> totals) {
		List<String[]> lines = new ArrayList<>();
		lines.add(new String[] { tab.label("beforeTax", "Total Amount Before Tax"), amount(totals.get("subtotal")) });
		if (ctx.tax().cgst().signum() > 0 || ctx.tax().igst().signum() == 0) {
			lines.add(new String[] { taxLabel(tab, "cgst", ctx.tax().cgst()), amount(totals.get("cgst")) });
			lines.add(new String[] { taxLabel(tab, "sgst", ctx.tax().sgst()), amount(totals.get("sgst")) });
		}
		lines.add(new String[] { taxLabel(tab, "igst", ctx.tax().igst()),
				ctx.tax().igst().signum() > 0 ? amount(totals.get("igst")) : "-" });
		lines.add(new String[] { tab.label("taxAmount", "Tax Amount GST"), amount(totals.get("totalTax")) });
		lines.add(new String[] { tab.label("afterTax", "Total Amount After Tax"), amount(totals.get("grandTotal")) });
		return lines;
	}

	private static String taxLabel(Tab tab, String key, BigDecimal rate) {
		String base = tab.label(key, key.toUpperCase(Locale.ROOT));
		return rate.signum() > 0 ? base + " @ " + rate.stripTrailingZeros().toPlainString() + "%" : base;
	}

	private Tax tax(Module module, Long tenantId, String code) {
		String lookup = StringUtils.hasText(module.attr("taxLookup")) ? module.attr("taxLookup") : "GST_SELECTION";
		String wanted = StringUtils.hasText(code) ? code : module.attr("defaultTax");
		Map<String, Object> row = StringUtils.hasText(wanted) ? support.lookupRow(lookup, wanted, tenantId) : Map.of();
		if (row.isEmpty() && StringUtils.hasText(module.attr("defaultTax"))) {
			row = support.lookupRow(lookup, module.attr("defaultTax"), tenantId);
			wanted = module.attr("defaultTax");
		}
		BigDecimal cgst = rate(row.get("attribute1"));
		BigDecimal sgst = rate(row.get("attribute2"));
		BigDecimal igst = rate(row.get("attribute3"));
		return new Tax(row.isEmpty() ? "" : text(row.get("meaning")).isEmpty() ? wanted : text(row.get("meaning")), cgst, sgst, igst);
	}

	private static BigDecimal rate(Object raw) {
		BigDecimal value = decimal(raw);
		return value == null ? BigDecimal.ZERO : value;
	}

	Map<String, Object> providerFor(Module module, Long tenantId) {
		String table = module.table("providerTable", "vendor_profile");
		Map<String, Object> out = new LinkedHashMap<>();
		if (!support.tableExists(table)) {
			return out;
		}
		TableSchema schema = support.schema(table);
		List<Object> args = new ArrayList<>();
		String sql = "SELECT * FROM " + TableSchemaService.quote(table);
		if (schema.hasColumn("tenant_id")) {
			sql += " WHERE (tenant_id = ? OR tenant_id IS NULL)";
			args.add(tenantId);
			if (schema.hasColumn("status")) {
				sql += " AND UPPER(COALESCE(status, 'ACTIVE')) = 'ACTIVE'";
			}
		}
		sql += " ORDER BY " + TableSchemaService.quote(schema.idColumn()) + " DESC LIMIT 1";
		List<Map<String, Object>> rows = support.jdbc().queryForList(sql, args.toArray());
		if (rows.isEmpty()) {
			return out;
		}
		Map<String, Object> row = rows.get(0);
		Map<String, Object> fields = map(module.attrs().get("provider"));
		for (Map.Entry<String, Object> entry : fields.entrySet()) {
			Object value = entry.getValue();
			if (value instanceof List<?> list) {
				List<String> parts = new ArrayList<>();
				for (Object column : list) {
					String part = text(row.get(text(column).toLowerCase(Locale.ROOT)));
					if (StringUtils.hasText(part)) {
						parts.add(part);
					}
				}
				out.put(entry.getKey(), String.join(", ", parts));
			} else {
				out.put(entry.getKey(), text(row.get(text(value).toLowerCase(Locale.ROOT))));
			}
		}
		return out;
	}

	private Map<String, Object> receiver(Module module, Map<String, Object> header) {
		Map<String, Object> out = new LinkedHashMap<>();
		Long clientId = asLong(header.get("bill_to_customer_id"));
		out.put("clientId", clientId);
		if (clientId == null || !support.hasCustomers()) {
			return out;
		}
		Map<String, Object> rows = new LinkedHashMap<>();
		rows.put("account", first("SELECT * FROM cust_accounts WHERE cust_account_id = ?", clientId));
		Long siteId = asLong(header.get("bill_to_site_id"));
		rows.put("site", siteId == null || !support.tableExists("cust_acct_sites_all") ? Map.of()
				: first("SELECT * FROM cust_acct_sites_all WHERE cust_acct_site_id = ?", siteId));
		Long contactId = asLong(header.get("bill_to_contact_id"));
		rows.put("contact", contactId == null || !support.tableExists("cust_acct_contacts") ? Map.of()
				: first("SELECT * FROM cust_acct_contacts WHERE contact_id = ?", contactId));
		Map<String, Object> mapping = map(module.attrs().get("receiver"));
		for (Map.Entry<String, Object> entry : mapping.entrySet()) {
			Object value = entry.getValue();
			List<String> paths = value instanceof List<?> list ? list.stream().map(ReportSupport::text).toList() : List.of(text(value));
			List<String> parts = new ArrayList<>();
			for (String path : paths) {
				String[] bits = path.split("\\.", 2);
				if (bits.length < 2) {
					continue;
				}
				String part = text(map(rows.get(bits[0])).get(bits[1].toLowerCase(Locale.ROOT)));
				if (StringUtils.hasText(part)) {
					parts.add(part);
				}
			}
			out.put(entry.getKey(), String.join(", ", parts));
		}
		if (!StringUtils.hasText(text(out.get("contactNo"))) && StringUtils.hasText(text(header.get("customer_contact_phone")))) {
			out.put("contactNo", text(header.get("customer_contact_phone")));
		}
		return out;
	}

	private Map<String, Object> first(String sql, Object id) {
		List<Map<String, Object>> rows = support.jdbc().queryForList(sql, id);
		return rows.isEmpty() ? Map.of() : rows.get(0);
	}

	private Map<String, Object> saved(Context ctx, String ra) {
		TableSchema schema = schema(ctx);
		List<Map<String, Object>> rows = support.jdbc().queryForList(
				"SELECT * FROM " + TableSchemaService.quote(schema.tableName())
						+ " WHERE tenant_id = ? AND order_id = ? AND UPPER(TRIM(ra_no)) = UPPER(TRIM(?)) ORDER BY "
						+ TableSchemaService.quote(schema.idColumn()) + " DESC LIMIT 1",
				ctx.tenantId(), ctx.order().get("orderId"), ra);
		return rows.isEmpty() ? null : rows.get(0);
	}

	private TableSchema schema(Context ctx) {
		return schema(ctx.module());
	}

	private TableSchema schema(Module module) {
		String table = module.table("tableName", "order_billing_invoice_details_all");
		if (!support.tableExists(table)) {
			throw new InvalidRequestException("The table " + table + " is not set up yet.");
		}
		TableSchema schema = support.schema(table);
		for (String column : List.of("tenant_id", "order_id", "ra_no", "invoice_number")) {
			if (!schema.hasColumn(column)) {
				throw new InvalidRequestException("The table " + table + " needs a " + column + " column.");
			}
		}
		return schema;
	}

	private String fileName(Context ctx, String suffix, String ext) {
		String base = text(ctx.order().get("workOrder")) + "_" + suffix;
		return base.replaceAll("[^A-Za-z0-9._-]+", "_") + "." + ext;
	}

	private static String promptOf(Tab tab, String javaName, String fallback) {
		Field field = tab.field(javaName);
		return field == null ? fallback : field.prompt();
	}

	private static String yesNo(Object raw, Module module) {
		boolean yes = raw instanceof Boolean b ? b : "Y".equalsIgnoreCase(text(raw)) || "true".equalsIgnoreCase(text(raw));
		return yes ? module.label("yes", "YES") : module.label("no", "NO");
	}

	private static void rowPair(RtfDocument doc, int[] lbl, String l1, String v1, String l2, String v2) {
		doc.row(List.of(Cell.of(l1, lbl[0]).bold().shade(RtfDocument.SHADE_LIGHT), Cell.of(v1, lbl[1]),
				Cell.of(l2, lbl[0]).bold().shade(RtfDocument.SHADE_LIGHT), Cell.of(v2, lbl[1])));
	}

	static void letterhead(RtfDocument doc, Map<String, Object> provider, int w) {
		String name = text(provider.get("companyName"));
		if (!StringUtils.hasText(name)) {
			return;
		}
		doc.coloredHeading(name.toUpperCase(Locale.ROOT), 32, 'c');
		if (StringUtils.hasText(text(provider.get("address")))) {
			doc.paragraph(text(provider.get("address")), 'c', false, 18);
		}
		List<String> contact = new ArrayList<>();
		for (String key : List.of("contactNumber", "email", "gstNo")) {
			if (StringUtils.hasText(text(provider.get(key)))) {
				contact.add(text(provider.get(key)));
			}
		}
		if (!contact.isEmpty()) {
			doc.muted(String.join("  |  ", contact), 'c');
		}
		doc.space();
	}

	private static void footer(RtfDocument doc, Map<String, Object> provider, Tab tab) {
		List<String> parts = new ArrayList<>();
		if (StringUtils.hasText(text(provider.get("contactNumber")))) {
			parts.add(tab.label("phone", "Phone") + ": " + text(provider.get("contactNumber")));
		}
		if (StringUtils.hasText(text(provider.get("email")))) {
			parts.add(tab.label("emailFooter", "Email") + ": " + text(provider.get("email")));
		}
		if (!parts.isEmpty()) {
			doc.space();
			doc.muted(String.join("    ", parts), 'c');
		}
	}

	private static Cell head(String text, int width) {
		return Cell.of(text, width).bold().center().shade(RtfDocument.SHADE_DARK);
	}

	private static int[] columnParts(List<Field> columns) {
		int[] parts = new int[columns.size()];
		for (int i = 0; i < columns.size(); i++) {
			BigDecimal width = decimal(columns.get(i).attrs().get("width"));
			parts[i] = width == null ? 10 : width.intValue();
		}
		return parts;
	}

	private static String cellText(Map<String, Object> row, Field column) {
		Object value = row.get(column.javaName());
		if (column.isNumber()) {
			String format = column.attr("format");
			return "qty".equalsIgnoreCase(format) ? plain3(value) : amount(value);
		}
		return text(value);
	}

	static BigDecimal num(Object raw) {
		BigDecimal value = decimal(raw);
		return value == null ? BigDecimal.ZERO : value;
	}

	private static BigDecimal qty(BigDecimal value) {
		return value.setScale(3, RoundingMode.HALF_UP);
	}

	private static BigDecimal money(BigDecimal value) {
		return value.setScale(2, RoundingMode.HALF_UP);
	}

	static String amount(Object raw) {
		BigDecimal value = num(raw).setScale(2, RoundingMode.HALF_UP);
		return indian(value);
	}

	private static String plain3(Object raw) {
		return num(raw).setScale(3, RoundingMode.HALF_UP).toPlainString();
	}

	private static String plain(Object raw) {
		return num(raw).stripTrailingZeros().toPlainString();
	}

	static String indian(BigDecimal value) {
		boolean negative = value.signum() < 0;
		String plain = value.abs().setScale(2, RoundingMode.HALF_UP).toPlainString();
		String whole = plain.substring(0, plain.indexOf('.'));
		String fraction = plain.substring(plain.indexOf('.'));
		StringBuilder out = new StringBuilder();
		int len = whole.length();
		if (len <= 3) {
			out.append(whole);
		} else {
			String last = whole.substring(len - 3);
			String rest = whole.substring(0, len - 3);
			StringBuilder grouped = new StringBuilder();
			for (int i = rest.length(); i > 0; i -= 2) {
				int start = Math.max(0, i - 2);
				grouped.insert(0, rest.substring(start, i));
				if (start > 0) {
					grouped.insert(0, ',');
				}
			}
			out.append(grouped).append(',').append(last);
		}
		return (negative ? "-" : "") + out + fraction;
	}

	private static LocalDate localDate(Object raw) {
		String value = dateText(raw);
		try {
			return StringUtils.hasText(value) ? LocalDate.parse(value) : null;
		} catch (Exception ex) {
			return null;
		}
	}

	static String display(Object raw) {
		LocalDate date = localDate(raw);
		return date == null ? text(raw) : date.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
	}
}
