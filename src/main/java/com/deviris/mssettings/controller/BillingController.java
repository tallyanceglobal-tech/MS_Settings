package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.impl.BillingInvoices;
import com.deviris.mssettings.service.impl.BillingInvoices.Document;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({
		"/api/internal/v1/billing-invoice",
		"/api/external/v1/billing-invoice"
})
@Tag(name = "Billing & Invoice", description = "Invoice, invoice abstract and client format per work order and RA No")
public class BillingController {

	private final BillingInvoices billing;

	public BillingController(BillingInvoices billing) {
		this.billing = billing;
	}

	@GetMapping("/invoice")
	@Operation(summary = "Invoice lines, taxes and totals for a work order and RA No")
	public ResponseEntity<Map<String, Object>> invoice(@RequestParam(required = false) Long orderId,
			@RequestParam(required = false) String raNo) {
		return ResponseEntity.ok(billing.invoice(orderId, raNo));
	}

	@PostMapping("/invoice")
	@Operation(summary = "Save the invoice of a work order and RA No")
	public ResponseEntity<Map<String, Object>> saveInvoice(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(billing.saveInvoice(body));
	}

	@GetMapping("/invoices")
	@Operation(summary = "Saved invoices, optionally of one work order")
	public ResponseEntity<List<Map<String, Object>>> invoices(@RequestParam(required = false) Long orderId) {
		return ResponseEntity.ok(billing.invoices(orderId));
	}

	@GetMapping("/invoice/rtf")
	@Operation(summary = "Download the saved invoice as an RTF document")
	public ResponseEntity<byte[]> invoiceRtf(@RequestParam(required = false) Long orderId,
			@RequestParam(required = false) String raNo) {
		return rtf(billing.invoiceRtf(orderId, raNo));
	}

	@GetMapping("/abstract")
	@Operation(summary = "Previous, present and cumulative bill of a work order up to an RA No")
	public ResponseEntity<Map<String, Object>> abstractData(@RequestParam(required = false) Long orderId,
			@RequestParam(required = false) String raNo) {
		return ResponseEntity.ok(billing.abstractData(orderId, raNo));
	}

	@PostMapping("/abstract")
	@Operation(summary = "Save the signatures of the invoice abstract")
	public ResponseEntity<Map<String, Object>> saveAbstract(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(billing.saveAbstract(body));
	}

	@GetMapping("/abstract/rtf")
	@Operation(summary = "Download the invoice abstract as an RTF document")
	public ResponseEntity<byte[]> abstractRtf(@RequestParam(required = false) Long orderId,
			@RequestParam(required = false) String raNo) {
		return rtf(billing.abstractRtf(orderId, raNo));
	}

	@GetMapping("/client-format")
	@Operation(summary = "Client format sheet of a work order and RA No")
	public ResponseEntity<Map<String, Object>> clientFormat(@RequestParam(required = false) Long orderId,
			@RequestParam(required = false) String raNo) {
		return ResponseEntity.ok(billing.clientFormat(orderId, raNo));
	}

	@PostMapping("/client-format")
	@Operation(summary = "Save the client format entries")
	public ResponseEntity<Map<String, Object>> saveClientFormat(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(billing.saveClientFormat(body));
	}

	@GetMapping("/client-format/rtf")
	@Operation(summary = "Download the client format as an RTF document")
	public ResponseEntity<byte[]> clientFormatRtf(@RequestParam(required = false) Long orderId,
			@RequestParam(required = false) String raNo) {
		return rtf(billing.clientFormatRtf(orderId, raNo));
	}

	static ResponseEntity<byte[]> rtf(Document document) {
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
						.filename(document.fileName(), StandardCharsets.UTF_8).build().toString())
				.header(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION)
				.contentType(MediaType.parseMediaType("application/rtf"))
				.body(document.bytes());
	}
}
