package com.deviris.mssettings.service;

import java.util.List;
import java.util.Map;

public interface ProductionService {

	Map<String, Object> workOrders(String search, List<Long> clientIds, Integer page, Integer size);

	Map<String, Object> services(Long orderId, Integer page, Integer size);

	Map<String, Object> uoms(Long lineId);

	Map<String, Object> raNumbers(Long lineId, String scope);

	Map<String, Object> fabricationSections(Long lineId, String search, Integer page, Integer size);

	Map<String, Object> fabricationPreview(Map<String, Object> body);

	Map<String, Object> lineContext(Long lineId);

	Map<String, Object> records(Long lineId, String raNo);

	Map<String, Object> deleteRecord(Long lineId, String raNo, String drawingNo, String markNo);

	Map<String, Object> fabricationMarks(Long lineId);

	Map<String, Object> fabricationBom(Long lineId, String drawingNo, String markNo);

	Map<String, Object> deleteBomRow(Long lineId, Long entryId);

	Map<String, Object> submitFabrication(Map<String, Object> body);

	Map<String, Object> stagePool(Long lineId);

	Map<String, Object> submitStage(Map<String, Object> body);

	Map<String, Object> moveTargets(Long orderId, String dataModule, Long lineId, Integer page, Integer size);
}
