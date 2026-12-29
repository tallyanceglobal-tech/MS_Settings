package com.deviris.mssettings.dto;

import java.util.List;

public class LookupTypesResponse {

	private int page;
	private int size;
	private long totalElements;
	private int totalPages;
	private long count;
	private List<LookupTypeResponse> data;

	public LookupTypesResponse() {
	}

	public LookupTypesResponse(int page, int size, long totalElements, int totalPages, List<LookupTypeResponse> data) {
		this.page = page;
		this.size = size;
		this.totalElements = totalElements;
		this.totalPages = totalPages;
		this.count = data == null ? 0 : data.size();
		this.data = data;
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

	public List<LookupTypeResponse> getData() {
		return data;
	}

	public void setData(List<LookupTypeResponse> data) {
		this.data = data;
	}
}
