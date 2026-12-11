package com.deviris.mssettings.dto;

import java.util.List;
import java.util.Map;

public class LookupValuesResponse {

	private String lookupType;
	private int page;
	private int size;
	private long totalElements;
	private int totalPages;
	private long count;
	private List<Map<String, Object>> data;

	public LookupValuesResponse() {
	}

	public LookupValuesResponse(String lookupType, int page, int size, long totalElements, int totalPages,
			List<Map<String, Object>> data) {
		this.lookupType = lookupType;
		this.page = page;
		this.size = size;
		this.totalElements = totalElements;
		this.totalPages = totalPages;
		this.count = data == null ? 0 : data.size();
		this.data = data;
	}

	public String getLookupType() {
		return lookupType;
	}

	public void setLookupType(String lookupType) {
		this.lookupType = lookupType;
	}

	public int getPage() {
		return page;
	}

	public void setPage(int page) {
		this.page = page;
	}

	public int getSize() {
		return size;
	}

	public void setSize(int size) {
		this.size = size;
	}

	public long getTotalElements() {
		return totalElements;
	}

	public void setTotalElements(long totalElements) {
		this.totalElements = totalElements;
	}

	public int getTotalPages() {
		return totalPages;
	}

	public void setTotalPages(int totalPages) {
		this.totalPages = totalPages;
	}

	public long getCount() {
		return count;
	}

	public void setCount(long count) {
		this.count = count;
	}

	public List<Map<String, Object>> getData() {
		return data;
	}

	public void setData(List<Map<String, Object>> data) {
		this.data = data;
	}
}
