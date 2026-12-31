package com.deviris.mssettings.service;

import java.util.List;
import java.util.Map;

public interface ReportService {

	Map<String, Object> orderStatusClients(String search, Integer page, Integer size);

	Map<String, Object> orderStatusWorkOrders(Long clientId, String search, Integer page, Integer size);

	Map<String, Object> orderStatus(Long clientId, List<Long> orderIds, boolean markTotals);
}
