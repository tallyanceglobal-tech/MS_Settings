package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({
		"/api/internal/v1/reports-analytics",
		"/api/external/v1/reports-analytics"
})
@Tag(name = "Reports and analytics", description = "Order status and other reports")
public class ReportController {

	private final ReportService reportService;

	public ReportController(ReportService reportService) {
		this.reportService = reportService;
	}

	@GetMapping("/order-status/clients")
	@Operation(summary = "Clients that have work orders")
	public ResponseEntity<Map<String, Object>> clients(
			@RequestParam(required = false) String search,
			@RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return ResponseEntity.ok(reportService.orderStatusClients(search, page, size));
	}

	@GetMapping("/order-status/work-orders")
	@Operation(summary = "Work orders of a client")
	public ResponseEntity<Map<String, Object>> workOrders(
			@RequestParam(required = false) Long clientId,
			@RequestParam(required = false) String search,
			@RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return ResponseEntity.ok(reportService.orderStatusWorkOrders(clientId, search, page, size));
	}

	@GetMapping("/order-status")
	@Operation(summary = "Order status: work order qty, qty done per RA No, total completion and balance per service")
	public ResponseEntity<Map<String, Object>> orderStatus(
			@RequestParam(required = false) Long clientId,
			@RequestParam List<Long> orderIds,
			@RequestParam(defaultValue = "false") boolean markTotals) {
		return ResponseEntity.ok(reportService.orderStatus(clientId, orderIds, markTotals));
	}
}
