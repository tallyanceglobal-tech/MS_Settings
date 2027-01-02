package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.ProductionService;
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
		"/api/internal/v1/production-management",
		"/api/external/v1/production-management"
})
@Tag(name = "Production management", description = "Fabrication, erection, alignment and painting production")
public class ProductionController {

	private final ProductionService productionService;

	public ProductionController(ProductionService productionService) {
		this.productionService = productionService;
	}

	@GetMapping("/work-orders")
	@Operation(summary = "Work orders that have lines with production set up")
	public ResponseEntity<Map<String, Object>> workOrders(
			@RequestParam(required = false) String search,
			@RequestParam(required = false) List<Long> clientIds,
			@RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return ResponseEntity.ok(productionService.workOrders(search, clientIds, page, size));
	}

	@GetMapping("/services")
	@Operation(summary = "Service descriptions (order lines) of a work order")
	public ResponseEntity<Map<String, Object>> services(
			@RequestParam(required = false) Long orderId,
			@RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return ResponseEntity.ok(productionService.services(orderId, page, size));
	}

	@GetMapping("/uoms")
	@Operation(summary = "UOM of a service description")
	public ResponseEntity<Map<String, Object>> uoms(@RequestParam(required = false) Long lineId) {
		return ResponseEntity.ok(productionService.uoms(lineId));
	}

	@GetMapping("/ra-numbers")
	@Operation(summary = "RA numbers already used for a service description")
	public ResponseEntity<Map<String, Object>> raNumbers(
			@RequestParam(required = false) Long lineId,
			@RequestParam(required = false) String scope) {
		return ResponseEntity.ok(productionService.raNumbers(lineId, scope));
	}

	@GetMapping("/line")
	@Operation(summary = "Data module, UOM, stages and Move To of a service description")
	public ResponseEntity<Map<String, Object>> line(@RequestParam Long lineId) {
		return ResponseEntity.ok(productionService.lineContext(lineId));
	}

	@GetMapping("/records")
	@Operation(summary = "Production done for a service description, optionally for one RA No")
	public ResponseEntity<Map<String, Object>> records(
			@RequestParam Long lineId,
			@RequestParam(required = false) String raNo) {
		return ResponseEntity.ok(productionService.records(lineId, raNo));
	}

	@DeleteMapping("/records")
	@Operation(summary = "Delete the production of one mark in one RA No and undo its Move To")
	public ResponseEntity<Map<String, Object>> deleteRecord(
			@RequestParam Long lineId,
			@RequestParam String raNo,
			@RequestParam(required = false) String drawingNo,
			@RequestParam String markNo) {
		return ResponseEntity.ok(productionService.deleteRecord(lineId, raNo, drawingNo, markNo));
	}

	@GetMapping("/fabrication/marks")
	@Operation(summary = "Marks of a fabrication service with produced and remaining qty")
	public ResponseEntity<Map<String, Object>> fabricationMarks(@RequestParam Long lineId) {
		return ResponseEntity.ok(productionService.fabricationMarks(lineId));
	}

	@GetMapping("/fabrication/bom")
	@Operation(summary = "BOM rows, stages and editable columns of one mark")
	public ResponseEntity<Map<String, Object>> fabricationBom(
			@RequestParam Long lineId,
			@RequestParam(required = false) String drawingNo,
			@RequestParam String markNo) {
		return ResponseEntity.ok(productionService.fabricationBom(lineId, drawingNo, markNo));
	}

	@GetMapping("/fabrication/sections")
	@Operation(summary = "Section codes from the section master of the fabrication module")
	public ResponseEntity<Map<String, Object>> fabricationSections(
			@RequestParam(required = false) Long lineId,
			@RequestParam(required = false) String search,
			@RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return ResponseEntity.ok(productionService.fabricationSections(lineId, search, page, size));
	}

	@PostMapping("/fabrication/preview")
	@Operation(summary = "Recalculate the BOM rows and mark weight of one mark with unsaved edits")
	public ResponseEntity<Map<String, Object>> fabricationPreview(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(productionService.fabricationPreview(body));
	}

	@DeleteMapping("/fabrication/bom/{entryId}")
	@Operation(summary = "Delete one BOM row from the drawing entry and recalculate the mark weight")
	public ResponseEntity<Map<String, Object>> deleteBomRow(
			@PathVariable Long entryId,
			@RequestParam Long lineId) {
		return ResponseEntity.ok(productionService.deleteBomRow(lineId, entryId));
	}

	@PostMapping("/fabrication/submit")
	@Operation(summary = "Save fabrication stages and qty for an RA No and move the marks to the Move To line")
	public ResponseEntity<Map<String, Object>> submitFabrication(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(productionService.submitFabrication(body));
	}

	@GetMapping("/stage/pool")
	@Operation(summary = "Marks waiting for erection, alignment or painting with remaining qty")
	public ResponseEntity<Map<String, Object>> stagePool(@RequestParam Long lineId) {
		return ResponseEntity.ok(productionService.stagePool(lineId));
	}

	@PostMapping("/stage/submit")
	@Operation(summary = "Save erection, alignment or painting qty for an RA No and move the marks on")
	public ResponseEntity<Map<String, Object>> submitStage(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(productionService.submitStage(body));
	}
}
