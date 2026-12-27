package com.deviris.mssettings.dto;

import java.util.ArrayList;
import java.util.List;

public class SettingGroupResponse {

	private String groupName;
	private Long seqNo;
	private List<MenuItemResponse> items = new ArrayList<>();

	public String getGroupName() {
		return groupName;
	}

	public void setGroupName(String groupName) {
		this.groupName = groupName;
	}

	public Long getSeqNo() {
		return seqNo;
	}

	public void setSeqNo(Long seqNo) {
		this.seqNo = seqNo;
	}

	public List<MenuItemResponse> getItems() {
		return items;
	}

	public void setItems(List<MenuItemResponse> items) {
		this.items = items;
	}
}
