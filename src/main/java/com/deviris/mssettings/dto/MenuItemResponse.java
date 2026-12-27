package com.deviris.mssettings.dto;

public class MenuItemResponse {

	private Long menuId;
	private String uiName;
	private Long seqNo;
	private String menuType;
	private String uiIcon;
	private String groupName;
	private Long groupSubSeqNo;
	private String perName;
	private String uiUrl;
	private Long tenantId;

	public Long getMenuId() {
		return menuId;
	}

	public void setMenuId(Long menuId) {
		this.menuId = menuId;
	}

	public String getUiName() {
		return uiName;
	}

	public void setUiName(String uiName) {
		this.uiName = uiName;
	}

	public Long getSeqNo() {
		return seqNo;
	}

	public void setSeqNo(Long seqNo) {
		this.seqNo = seqNo;
	}

	public String getMenuType() {
		return menuType;
	}

	public void setMenuType(String menuType) {
		this.menuType = menuType;
	}

	public String getUiIcon() {
		return uiIcon;
	}

	public void setUiIcon(String uiIcon) {
		this.uiIcon = uiIcon;
	}

	public String getGroupName() {
		return groupName;
	}

	public void setGroupName(String groupName) {
		this.groupName = groupName;
	}

	public Long getGroupSubSeqNo() {
		return groupSubSeqNo;
	}

	public void setGroupSubSeqNo(Long groupSubSeqNo) {
		this.groupSubSeqNo = groupSubSeqNo;
	}

	public String getPerName() {
		return perName;
	}

	public void setPerName(String perName) {
		this.perName = perName;
	}

	public String getUiUrl() {
		return uiUrl;
	}

	public void setUiUrl(String uiUrl) {
		this.uiUrl = uiUrl;
	}

	public Long getTenantId() {
		return tenantId;
	}

	public void setTenantId(Long tenantId) {
		this.tenantId = tenantId;
	}
}
