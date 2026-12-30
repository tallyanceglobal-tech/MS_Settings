package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.DrawingEntryLayout;

import java.util.List;

public interface DrawingEntryLayoutService {

	/**
	 * Enabled columns for a data module and UOM kind, HEADER section first, each section in seq_no order.
	 * A row for the UOM kind replaces the ALL row of the same section and field.
	 */
	List<DrawingEntryLayout> resolve(String dataModule, String uomKind);
}
