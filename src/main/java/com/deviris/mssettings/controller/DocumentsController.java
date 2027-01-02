package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.impl.InspectionReports;
import com.deviris.mssettings.service.impl.ProjectEstimations;
import com.deviris.mssettings.service.impl.Quotations;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({
		"/api/internal/v1",
		"/api/external/v1"
})
@Tag(name = "Estimations, Quotations & Inspection", description = "Project estimations, quotations and inspection reports")
public class DocumentsController {

	private final ProjectEstimations estimations;
	private final Quotations quotations;
	private final InspectionReports inspections;

	public DocumentsController(ProjectEstimations estimations, Quotations quotations, InspectionReports inspections) {
		this.estimations = estimations;
		this.quotations = quotations;
		this.inspections = inspections;
	}

	@GetMapping("/project-estimations/clients")
	@Operation(summary = "Clients that have estimations")
	public ResponseEntity<Map<String, Object>> estimationClients(@RequestParam(required = false) String search) {
		return ResponseEntity.ok(estimations.clients(search));
	}

	@GetMapping("/project-estimations/projects")
	@Operation(summary = "Projects of a client that have estimations")
	public ResponseEntity<Map<String, Object>> estimationProjects(@RequestParam(required = false) String clientName,
			@RequestParam(required = false) String search) {
		return ResponseEntity.ok(estimations.projects(clientName, search));
	}

	@GetMapping("/project-estimations")
	@Operation(summary = "Estimation rows and totals of a client and project")
	public ResponseEntity<Map<String, Object>> estimation(@RequestParam(required = false) String clientName,
			@RequestParam(required = false) String projectName) {
		return ResponseEntity.ok(estimations.estimation(clientName, projectName));
	}

	@PostMapping("/project-estimations/calculate")
	@Operation(summary = "Calculate estimation amounts and totals")
	public ResponseEntity<Map<String, Object>> estimationPreview(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(estimations.preview(body));
	}

	@PostMapping("/project-estimations")
	@Operation(summary = "Save an estimation")
	public ResponseEntity<Map<String, Object>> saveEstimation(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(estimations.save(body));
	}

	@DeleteMapping("/project-estimations")
	@Operation(summary = "Delete the estimation of a client and project")
	public ResponseEntity<Map<String, Object>> deleteEstimation(@RequestParam String clientName, @RequestParam String projectName) {
		return ResponseEntity.ok(estimations.delete(clientName, projectName));
	}

	@GetMapping("/project-estimations/rtf")
	@Operation(summary = "Download an estimation as an RTF document")
	public ResponseEntity<byte[]> estimationRtf(@RequestParam String clientName, @RequestParam String projectName) {
		return BillingController.rtf(estimations.rtf(clientName, projectName));
	}

	@GetMapping("/quotations/setup")
	@Operation(summary = "Default values and terms of a quotation type")
	public ResponseEntity<Map<String, Object>> quotationSetup(@RequestParam String view) {
		return ResponseEntity.ok(quotations.setup(view));
	}

	@PostMapping("/quotations/calculate")
	@Operation(summary = "Calculate quotation amounts")
	public ResponseEntity<Map<String, Object>> quotationPreview(@RequestParam String view, @RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(quotations.preview(view, body));
	}

	@PostMapping("/quotations")
	@Operation(summary = "Save a quotation")
	public ResponseEntity<Map<String, Object>> saveQuotation(@RequestParam String view, @RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(quotations.save(view, body));
	}

	@GetMapping("/quotations")
	@Operation(summary = "Saved quotations")
	public ResponseEntity<List<Map<String, Object>>> quotations(@RequestParam(required = false) String search,
			@RequestParam(required = false) String view) {
		return ResponseEntity.ok(quotations.list(search, view));
	}

	@GetMapping("/quotations/{id}")
	@Operation(summary = "A saved quotation")
	public ResponseEntity<Map<String, Object>> quotation(@PathVariable Long id) {
		return ResponseEntity.ok(quotations.get(id));
	}

	@GetMapping("/quotations/{id}/rtf")
	@Operation(summary = "Download a saved quotation as an RTF document")
	public ResponseEntity<byte[]> quotationRtf(@PathVariable Long id) {
		return BillingController.rtf(quotations.rtf(id));
	}

	@PostMapping("/quotations/rtf")
	@Operation(summary = "Download a quotation as an RTF document without saving")
	public ResponseEntity<byte[]> quotationPreviewRtf(@RequestParam String view, @RequestBody Map<String, Object> body) {
		return BillingController.rtf(quotations.rtfPreview(view, body));
	}

	@GetMapping("/inspection-reports/drawings")
	@Operation(summary = "Drawing numbers of work orders")
	public ResponseEntity<Map<String, Object>> inspectionDrawings(@RequestParam(required = false) List<Long> orderIds,
			@RequestParam(required = false) List<String> buildings, @RequestParam(required = false) String search) {
		return ResponseEntity.ok(inspections.drawings(orderIds, buildings, search));
	}

	@GetMapping("/inspection-reports/marks")
	@Operation(summary = "Mark numbers of drawings")
	public ResponseEntity<Map<String, Object>> inspectionMarks(@RequestParam(required = false) List<Long> orderIds,
			@RequestParam(required = false) List<String> drawingNos, @RequestParam(required = false) String search) {
		return ResponseEntity.ok(inspections.marks(orderIds, drawingNos, search));
	}

	@GetMapping("/inspection-reports/details")
	@Operation(summary = "Quantities, weights and section changes of a mark")
	public ResponseEntity<Map<String, Object>> inspectionDetails(@RequestParam(required = false) Long orderId,
			@RequestParam(required = false) String drawingNo, @RequestParam(required = false) String markNo) {
		return ResponseEntity.ok(inspections.details(orderId, drawingNo, markNo));
	}

	@GetMapping("/inspection-reports/next-number")
	@Operation(summary = "Next inspection report number for a prefix")
	public ResponseEntity<Map<String, Object>> inspectionNext(@RequestParam(required = false) String prefix) {
		return ResponseEntity.ok(inspections.nextNumber(prefix));
	}

	@PostMapping("/inspection-reports")
	@Operation(summary = "Save an inspection report")
	public ResponseEntity<Map<String, Object>> saveInspection(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(inspections.save(body));
	}

	@GetMapping("/inspection-reports")
	@Operation(summary = "Saved inspection reports")
	public ResponseEntity<List<Map<String, Object>>> inspectionList(@RequestParam(required = false) String search) {
		return ResponseEntity.ok(inspections.list(search));
	}

	@GetMapping("/inspection-reports/report")
	@Operation(summary = "A saved inspection report")
	public ResponseEntity<Map<String, Object>> inspection(@RequestParam String reportNo) {
		return ResponseEntity.ok(inspections.get(reportNo));
	}

	@GetMapping("/inspection-reports/rtf")
	@Operation(summary = "Download an inspection report as an RTF document")
	public ResponseEntity<byte[]> inspectionRtf(@RequestParam String reportNo) {
		return BillingController.rtf(inspections.rtf(reportNo));
	}
}
