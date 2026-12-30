package com.deviris.mssettings.controller;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.service.DrawingEntryLayoutService;
import com.deviris.mssettings.service.ResponseFieldFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.util.StringUtils;

import java.util.List;

@RestController
@RequestMapping({
		"/api/internal/v1/drawing-entry-layout",
		"/api/external/v1/drawing-entry-layout"
})
@Tag(name = "Drawing entry layout", description = "Columns and labels of the drawing entry screens, from drawing_entry_layout")
public class DrawingEntryLayoutController {

	@Autowired
	private DrawingEntryLayoutService drawingEntryLayoutService;

	@Autowired
	private ResponseFieldFilter responseFieldFilter;

	@GetMapping
	@Operation(summary = "Columns for a data module and UOM kind (HEADER first, then ROW, each in seq_no order).")
	public ResponseEntity<?> resolve(
			@Parameter(description = "FABRICATION, ERECTION, ALIGNMENT, PAINTING or PREFABRICATED")
			@RequestParam(required = false) String dataModule,
			@Parameter(description = "WEIGHT, METER, INCH, SQM, CUM or EACH. Omit for the ALL rows only.")
			@RequestParam(required = false) String uomKind,
			@Parameter(description = "Comma-separated fields to include, e.g. fieldName,label")
			@RequestParam(required = false) String fields) {
		if (!StringUtils.hasText(dataModule)) {
			throw new InvalidRequestException("Please choose a data module.");
		}
		List<?> rows = drawingEntryLayoutService.resolve(dataModule, uomKind);
		if (!responseFieldFilter.isRequested(fields)) {
			return ResponseEntity.ok(rows);
		}
		return ResponseEntity.ok(responseFieldFilter.apply(rows, fields));
	}
}
