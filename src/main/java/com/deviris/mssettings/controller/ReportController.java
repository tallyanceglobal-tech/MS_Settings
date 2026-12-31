package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.ReportService;
import com.deviris.mssettings.service.impl.BillingReports;
import com.deviris.mssettings.service.impl.DrawingReports;
import com.deviris.mssettings.service.impl.MaterialReports;
import com.deviris.mssettings.service.impl.ReportFilters;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashSet;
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
	private final ReportFilters filters;
	private final DrawingReports drawingReports;
	private final MaterialReports materialReports;
	private final BillingReports billingReports;

	public ReportController(
			ReportService reportService,
			ReportFilters filters,
			DrawingReports drawingReports,
			MaterialReports materialReports,
			BillingReports billingReports) {
		this.reportService = reportService;
		this.filters = filters;
		this.drawingReports = drawingReports;
		this.materialReports = materialReports;
		this.billingReports = billingReports;
	}

	@GetMapping("/catalog")
	@Operation(summary = "Report cards, from the REPORTS_ANALYTICS lookup")
	public ResponseEntity<List<Map<String, Object>>> catalog() {
		return ResponseEntity.ok(filters.catalog());
	}

	@GetMapping("/filters/clients")
	@Operation(summary = "Clients that have work orders")
	public ResponseEntity<Map<String, Object>> filterClients(
			@RequestParam(required = false) String search,
			@RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return ResponseEntity.ok(reportService.orderStatusClients(search, page, size));
	}

	@GetMapping("/filters/work-orders")
	@Operation(summary = "Work orders of one or more clients")
	public ResponseEntity<Map<String, Object>> filterWorkOrders(
			@RequestParam(required = false) List<Long> clientIds,
			@RequestParam(required = false) String search,
			@RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return ResponseEntity.ok(filters.workOrders(clientIds, search, page, size));
	}

	@GetMapping("/filters/projects")
	@Operation(summary = "Project names (department) of the work orders")
	public ResponseEntity<Map<String, Object>> filterProjects(@RequestParam(required = false) List<Long> orderIds) {
		return ResponseEntity.ok(filters.projects(orderIds));
	}

	@GetMapping("/filters/buildings")
	@Operation(summary = "Building names of the work orders")
	public ResponseEntity<Map<String, Object>> filterBuildings(@RequestParam(required = false) List<Long> orderIds) {
		return ResponseEntity.ok(filters.buildings(orderIds));
	}

	@GetMapping("/filters/services")
	@Operation(summary = "Service descriptions (order lines) that have production set up")
	public ResponseEntity<Map<String, Object>> filterServices(
			@RequestParam(required = false) List<Long> orderIds,
			@RequestParam(required = false) String source,
			HttpServletRequest request) {
		return ResponseEntity.ok(filters.services(orderIds, source, values(request, "modules")));
	}

	@GetMapping("/filters/ra-numbers")
	@Operation(summary = "RA numbers produced for the work orders")
	public ResponseEntity<Map<String, Object>> filterRaNumbers(
			@RequestParam(required = false) List<Long> orderIds,
			@RequestParam(required = false) List<Long> lineIds,
			HttpServletRequest request) {
		return ResponseEntity.ok(filters.raNumbers(orderIds, lineIds, values(request, "modules")));
	}

	@GetMapping("/date-wise/sources")
	@Operation(summary = "Report types for the date wise report, from the DATA_MODULE lookup")
	public ResponseEntity<Map<String, Object>> dateWiseSources(@RequestParam(required = false) String drawingSuffix) {
		return ResponseEntity.ok(filters.dateWiseSources(drawingSuffix));
	}

	@GetMapping("/target-date/levels")
	@Operation(summary = "Target levels, from the TARGET_DATE_LEVEL lookup")
	public ResponseEntity<Map<String, Object>> targetLevels() {
		return ResponseEntity.ok(filters.targetLevels());
	}

	@GetMapping("/drawing-status")
	@Operation(summary = "Drawings status: drawing marks with qty and weight done per service")
	public ResponseEntity<Map<String, Object>> drawingStatus(
			@RequestParam List<Long> orderIds,
			@RequestParam(required = false) List<Long> lineIds,
			@RequestParam(defaultValue = "false") boolean markTotals,
			HttpServletRequest request) {
		return ResponseEntity.ok(drawingReports.drawingStatus(orderIds, values(request, "buildings"), lineIds, markTotals));
	}

	@GetMapping("/material-requirement")
	@Operation(summary = "Material requirement per section with scrap allowance and balance")
	public ResponseEntity<Map<String, Object>> materialRequirement(@RequestParam Long orderId) {
		return ResponseEntity.ok(materialReports.requirement(orderId));
	}

	@GetMapping("/material-reconciliation")
	@Operation(summary = "Material reconciliation per section for an RA No")
	public ResponseEntity<Map<String, Object>> materialReconciliation(
			@RequestParam Long orderId,
			@RequestParam String raNo) {
		return ResponseEntity.ok(materialReports.reconciliation(orderId, raNo));
	}

	@GetMapping("/billing")
	@Operation(summary = "Billing: upto previous, present and cumulative qty and weight per service")
	public ResponseEntity<Map<String, Object>> billing(
			@RequestParam List<Long> orderIds,
			@RequestParam List<Long> lineIds,
			@RequestParam String raNo,
			@RequestParam(defaultValue = "false") boolean markTotals) {
		return ResponseEntity.ok(billingReports.billing(orderIds, lineIds, raNo, markTotals));
	}

	@GetMapping("/billing-measurement")
	@Operation(summary = "Billing measurement sheet with remarks for one service and RA numbers")
	public ResponseEntity<Map<String, Object>> billingMeasurement(
			@RequestParam Long orderId,
			@RequestParam Long lineId,
			HttpServletRequest request) {
		return ResponseEntity.ok(billingReports.measurement(orderId, lineId, values(request, "raNos")));
	}

	@GetMapping("/date-wise")
	@Operation(summary = "Date wise drawing entry or production between two dates")
	public ResponseEntity<Map<String, Object>> dateWise(
			@RequestParam List<Long> orderIds,
			@RequestParam String source,
			@RequestParam(required = false) List<Long> lineIds,
			@RequestParam String fromDate,
			@RequestParam String toDate,
			@RequestParam(defaultValue = "false") boolean markTotals) {
		return ResponseEntity.ok(drawingReports.dateWise(orderIds, source, lineIds, fromDate, toDate, markTotals));
	}

	@GetMapping("/target-date")
	@Operation(summary = "Marks whose target date is missed or near")
	public ResponseEntity<Map<String, Object>> targetDate(
			@RequestParam List<Long> orderIds,
			@RequestParam String level) {
		return ResponseEntity.ok(drawingReports.targetDate(orderIds, level));
	}

	private static List<String> values(HttpServletRequest request, String name) {
		String[] raw = request.getParameterValues(name);
		LinkedHashSet<String> out = new LinkedHashSet<>();
		if (raw != null) {
			for (String value : raw) {
				if (value != null && !value.isBlank()) {
					out.add(value.trim());
				}
			}
		}
		return new ArrayList<>(out);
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
