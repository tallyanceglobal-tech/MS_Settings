package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.impl.RawMaterialEntries;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping({
		"/api/internal/v1/raw-material-entry",
		"/api/external/v1/raw-material-entry"
})
@Tag(name = "Raw material entry", description = "Material receipts and transfers per work order")
public class RawMaterialController {

	private final RawMaterialEntries entries;

	public RawMaterialController(RawMaterialEntries entries) {
		this.entries = entries;
	}

	@GetMapping("/sections")
	@Operation(summary = "Section codes from the section master")
	public ResponseEntity<Map<String, Object>> sections(
			@RequestParam(required = false) String search,
			@RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return ResponseEntity.ok(entries.sections(search, page, size));
	}

	@GetMapping("/records")
	@Operation(summary = "Saved receipts or transfers for the selected filters")
	public ResponseEntity<Map<String, Object>> records(
			@RequestParam(required = false) String type,
			@RequestParam Map<String, String> params) {
		return ResponseEntity.ok(entries.records(type, params));
	}

	@PostMapping("/records")
	@Operation(summary = "Save new receipt or transfer rows")
	public ResponseEntity<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(entries.save(body));
	}

	@PutMapping("/records/{id}")
	@Operation(summary = "Update one saved row")
	public ResponseEntity<Map<String, Object>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
		return ResponseEntity.ok(entries.update(id, body));
	}

	@DeleteMapping("/records/{id}")
	@Operation(summary = "Delete one saved row")
	public ResponseEntity<Map<String, Object>> delete(@PathVariable Long id, @RequestParam(required = false) String type) {
		return ResponseEntity.ok(entries.delete(id, type));
	}
}
