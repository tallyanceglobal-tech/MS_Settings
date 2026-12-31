package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.ProductionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping({
		"/api/internal/v1/order-lines",
		"/api/external/v1/order-lines"
})
@Tag(name = "Order lines", description = "Move To choices of an order line")
public class OrderLineMoveController {

	private final ProductionService productionService;

	public OrderLineMoveController(ProductionService productionService) {
		this.productionService = productionService;
	}

	@GetMapping("/move-targets")
	@Operation(summary = "Lines of the same order this line can move to, from Core Lookup PRODUCTION_FLOW")
	public ResponseEntity<Map<String, Object>> moveTargets(
			@RequestParam(required = false) Long orderId,
			@RequestParam(required = false) String dataModule,
			@RequestParam(required = false) Long lineId,
			@RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return ResponseEntity.ok(productionService.moveTargets(orderId, dataModule, lineId, page, size));
	}
}
