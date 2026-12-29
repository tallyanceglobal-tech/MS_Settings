package com.deviris.mssettings.dto;

public class LookupTypeResponse {

	private String lookupType;
	private String lookupName;
	private String purpose;
	private boolean editable;
	private long valueCount;

	public LookupTypeResponse() {
	}

	public LookupTypeResponse(String lookupType, String lookupName, String purpose, boolean editable, long valueCount) {
		this.lookupType = lookupType;
		this.lookupName = lookupName;
		this.purpose = purpose;
		this.editable = editable;
		this.valueCount = valueCount;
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
}
