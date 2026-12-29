package com.deviris.mssettings.dto;

import java.util.List;

public class LookupValuesResponse {

	private String lookupType;
	private String lookupName;
	private String purpose;
	private boolean editable;
	private long valueCount;
	private int page;
	private int size;
	private long totalElements;
	private int totalPages;
	private long count;
	private List<?> data;

	public LookupValuesResponse() {
	}

	public LookupValuesResponse(String lookupType, int page, int size, long totalElements, int totalPages,
			List<?> data) {
		this.lookupType = lookupType;
		this.page = page;
		this.size = size;
		this.totalElements = totalElements;
		this.totalPages = totalPages;
		this.count = data == null ? 0 : data.size();
		this.valueCount = totalElements;
		this.data = data;
	}

	public String getLookupType() {
		return lookupType;
	}

	public void setLookupType(String lookupType) {
		this.lookupType = lookupType;
	}

	public String getLookupName() {
		return lookupName;
	}

	public void setLookupName(String lookupName) {
		this.lookupName = lookupName;
	}

	public String getPurpose() {
		return purpose;
	}

	public void setPurpose(String purpose) {
		this.purpose = purpose;
	}

	public boolean isEditable() {
		return editable;
	}

	public void setEditable(boolean editable) {
		this.editable = editable;
	}

	public long getValueCount() {
		return valueCount;
	}

	public void setValueCount(long valueCount) {
		this.valueCount = valueCount;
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

	public List<?> getData() {
		return data;
	}

	public void setData(List<?> data) {
		this.data = data;
	}
}
